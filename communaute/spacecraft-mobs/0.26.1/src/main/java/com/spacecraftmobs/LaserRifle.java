package com.spacecraftmobs;

import com.geckolib.animatable.GeoItem;
import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.util.GeckoLibUtil;
import com.spacecraftmobs.compat.Hulls;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Fusil laser à olivine. Clic gauche : tirer, clic droit maintenu : viser, R : recharger. Un cristal d'olivine par tir, 5 tirs par cellule.
 * Chaque tir est un trait d'énergie qui met du temps à arriver. Il ne blesse que les joueurs et les créatures : il s'arrête sur les blocs et les coques sans les abîmer.
 */
public final class LaserRifle extends Item implements GeoItem {
	public static final int CELL = 5;
	public static final float DAMAGE = 10;
	/** Vitesse d'un trait, en blocs par tick (environ 50 blocs par seconde). */
	public static final double SPEED = 2.6;
	/** Durées des animations, en ticks : tir, équipement, rechargement, et moment où la cellule neuve est enfoncée. */
	public static final int SHOT = 12, RELOAD = 44, INSERTED = 28;

	public static final DataComponentType<Integer> AMMO = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, SpaceCraftMobs.id("cristaux_charges"),
			DataComponentType.<Integer>builder().persistent(Codec.intRange(0, CELL)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
	private static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, SpaceCraftMobs.id("olivine_laser"));
	public static final LaserRifle ITEM = Registry.register(BuiltInRegistries.ITEM, KEY, new LaserRifle(new Item.Properties().setId(KEY).stacksTo(1).rarity(Rarity.RARE)
			.component(AMMO, 0).component(DataComponents.USE_EFFECTS, new UseEffects(false, false, 0.6f))));
	private static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE, SpaceCraftMobs.id("olivine_laser"));
	private static final DustParticleOptions SPARK = new DustParticleOptions(0xC8E445, 1f);

	/** Rempli côté client. */
	public static Consumer<Consumer<GeoRenderProvider>> renderer = consumer -> {};
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	private LaserRifle(Properties properties) {
		super(properties);
	}

	public static boolean held(LivingEntity entity) {
		return entity.getMainHandItem().getItem() == ITEM;
	}

	public static int ammo(ItemStack stack) {
		return stack.getOrDefault(AMMO, 0);
	}

	// --- Objet ----------------------------------------------------------------------------------------

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND)
			return InteractionResult.PASS;

		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return APPROXIMATELY_INFINITE_USE_DURATION;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.NONE;
	}

	@Override
	public boolean canDestroyBlock(ItemStack stack, BlockState state, Level level, BlockPos pos, LivingEntity user) {
		return false;
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return true;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.round(MAX_BAR_WIDTH * ammo(stack) / (float)CELL);
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return 0xC8E445;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable("item.spacecraft_mobs.olivine_laser.charge", ammo(stack), CELL).withColor(0xC8E445));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		renderer.accept(consumer);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}

	// --- Réseau ---------------------------------------------------------------------------------------

	/** Le client demande un tir ({@code reload} faux) ou un rechargement, avec la direction de son regard. */
	public record Request(boolean reload, float yaw, float pitch) implements CustomPacketPayload {
		public static final Type<Request> TYPE = new Type<>(SpaceCraftMobs.id("laser_demande"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Request::reload, ByteBufCodecs.FLOAT, Request::yaw,
				ByteBufCodecs.FLOAT, Request::pitch, Request::new);

		@Override
		public Type<Request> type() {
			return TYPE;
		}
	}

	/** Un trait part de {@code from}, à la vitesse {@code motion} en blocs par tick. */
	public record Bolt(int id, int shooter, Vec3 from, Vec3 motion) implements CustomPacketPayload {
		public static final Type<Bolt> TYPE = new Type<>(SpaceCraftMobs.id("laser_trait"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Bolt> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Bolt::id, ByteBufCodecs.VAR_INT, Bolt::shooter,
				Vec3.STREAM_CODEC, Bolt::from, Vec3.STREAM_CODEC, Bolt::motion, Bolt::new);

		@Override
		public Type<Bolt> type() {
			return TYPE;
		}
	}

	/** Ce trait s'arrête là. */
	public record Impact(int id, Vec3 at) implements CustomPacketPayload {
		public static final Type<Impact> TYPE = new Type<>(SpaceCraftMobs.id("laser_impact"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Impact> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Impact::id, Vec3.STREAM_CODEC, Impact::at, Impact::new);

		@Override
		public Type<Impact> type() {
			return TYPE;
		}
	}

	/** Début ({@code on}) ou abandon d'un rechargement. */
	public record Reload(int holder, boolean on) implements CustomPacketPayload {
		public static final Type<Reload> TYPE = new Type<>(SpaceCraftMobs.id("laser_recharge"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Reload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Reload::holder, ByteBufCodecs.BOOL, Reload::on, Reload::new);

		@Override
		public Type<Reload> type() {
			return TYPE;
		}
	}

	private static final class Hand {
		int nextShot;
		/** Tick de début du rechargement, -1 sinon. */
		int reload = -1;
		ItemStack rifle = ItemStack.EMPTY;
	}

	private static final Map<UUID, Hand> HANDS = new HashMap<>();

	static void initialize() {
		PayloadTypeRegistry.serverboundPlay().register(Request.TYPE, Request.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Bolt.TYPE, Bolt.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Impact.TYPE, Impact.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Reload.TYPE, Reload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Request.TYPE, (request, context) -> {
			ServerPlayer player = context.player();

			if (!held(player) || !player.isAlive() || player.isSpectator())
				return;

			if (request.reload())
				startReload(player);
			else if (Float.isFinite(request.yaw()) && Float.isFinite(request.pitch()))
				fire(player, Vec3.directionFromRotation(Mth.clamp(request.pitch(), -90, 90), Mth.wrapDegrees(request.yaw())));
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			FLYING.removeIf(Flight::step);

			for (Iterator<Map.Entry<UUID, Hand>> all = HANDS.entrySet().iterator(); all.hasNext();) {
				Map.Entry<UUID, Hand> entry = all.next();
				ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());

				if (player == null)
					all.remove();
				else if (entry.getValue().reload >= 0)
					reload(player, entry.getValue(), server.getTickCount());
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			HANDS.clear();
			FLYING.clear();
		});
	}

	private static void tell(ServerPlayer player, CustomPacketPayload payload) {
		ServerPlayNetworking.send(player, payload);

		for (ServerPlayer other : PlayerLookup.tracking(player))
			if (other != player)
				ServerPlayNetworking.send(other, payload);
	}

	private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}

	// --- Tir ------------------------------------------------------------------------------------------

	private static boolean fire(ServerPlayer player, Vec3 look) {
		ServerLevel level = player.level();
		Hand hand = HANDS.computeIfAbsent(player.getUUID(), id -> new Hand());
		int now = level.getServer().getTickCount();
		ItemStack rifle = player.getMainHandItem();

		// Un tick de marge : les paquets n'arrivent pas toujours régulièrement.
		if (hand.reload >= 0 || now < hand.nextShot - 1)
			return false;

		if (ammo(rifle) <= 0) {
			startReload(player);
			return false;
		}

		hand.nextShot = now + SHOT;
		rifle.set(AMMO, ammo(rifle) - 1);
		FLYING.add(new Flight(player, level, player.getEyePosition(), look.scale(SPEED).add(Hulls.momentum(player))));
		float pitch = 0.95f + level.getRandom().nextFloat() * 0.1f;
		sound(player, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 0.8f, 1.7f * pitch);
		sound(player, SoundEvents.FIREWORK_ROCKET_BLAST, 1f, 1.4f * pitch);
		sound(player, SoundEvents.WARDEN_SONIC_BOOM, 0.25f, 2f);
		return true;
	}

	private static final List<Flight> FLYING = new ArrayList<>();
	private static int boltIds;
	/** Tiré vers le haut ou le bas, il s'éteint à cette distance au-delà des limites du monde : il n'y a plus rien à toucher. */
	private static final int BEYOND = 64;

	/** Un trait en vol : avance d'un pas par tick et touche ce qu'il rencontre sur ce pas. */
	private static final class Flight {
		private final int id = ++boltIds;
		private final ServerPlayer shooter;
		private final ServerLevel level;
		private final Vec3 motion;
		private Vec3 at;

		Flight(ServerPlayer shooter, ServerLevel level, Vec3 from, Vec3 motion) {
			this.shooter = shooter;
			this.level = level;
			this.at = from;
			this.motion = motion;
			tell(new Bolt(this.id, shooter.getId(), from, motion));
		}

		private void tell(CustomPacketPayload payload) {
			// À tout le monde dans la dimension : il peut passer loin de son tireur.
			for (ServerPlayer player : this.level.players())
				ServerPlayNetworking.send(player, payload);
		}

		/**
		 * Peut-il aller jusque-là ? Tous les chunks que ce pas traverse doivent déjà être chargés, même ceux dont il ne fait que raser le coin :
		 * lire un bloc dans un chunk absent le générerait. {@code getChunkNow} ne charge rien et n'attend jamais.
		 */
		private boolean open(Vec3 to) {
			if (to.y > this.level.getMaxY() + BEYOND && this.motion.y > 0 || to.y < this.level.getMinY() - BEYOND && this.motion.y < 0)
				return false;

			for (int x = Mth.floor(Math.min(this.at.x, to.x)) >> 4; x <= Mth.floor(Math.max(this.at.x, to.x)) >> 4; x++)
				for (int z = Mth.floor(Math.min(this.at.z, to.z)) >> 4; z <= Mth.floor(Math.max(this.at.z, to.z)) >> 4; z++)
					if (this.level.getChunkSource().getChunkNow(x, z) == null)
						return false;

			return true;
		}

		/** Vrai quand il a fini sa course. */
		boolean step() {
			Vec3 to = this.at.add(this.motion);

			if (!open(to)) {
				tell(new Impact(this.id, this.at));
				return true;
			}

			Hulls.Surface wall = Hulls.between(this.level, this.at, to);

			if (wall != null)
				to = wall.point();

			EntityHitResult hit = ProjectileUtil.getEntityHitResult(this.level, this.shooter, this.at, to, new AABB(this.at, to).inflate(1), target -> hurts(this.shooter, target), 0.15f);

			if (hit != null) {
				to = hit.getLocation();
				Holder<DamageType> type = this.level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DAMAGE_TYPE);
				hit.getEntity().hurtServer(this.level, new DamageSource(type, this.shooter), DAMAGE);
			}

			this.at = to;

			if (hit == null && wall == null)
				return false;

			tell(new Impact(this.id, to));
			this.level.sendParticles(SPARK, to.x, to.y, to.z, 16, 0.12, 0.12, 0.12, 0);
			this.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 12, 0.05, 0.05, 0.05, 0.4);
			this.level.sendParticles(ParticleTypes.SMOKE, to.x, to.y, to.z, 4, 0.06, 0.06, 0.06, 0.01);
			this.level.playSound(null, to.x, to.y, to.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.9f, 1.5f);
			return true;
		}
	}

	/** Joueurs et créatures seulement ; les morceaux du maxi transmettent les dégâts au maxi. */
	private static boolean hurts(ServerPlayer shooter, Entity target) {
		if (target == shooter || !target.isAlive() || target.isSpectator() || target.isPassengerOfSameVehicle(shooter))
			return false;

		if (target instanceof Player other)
			return shooter.canHarmPlayer(other);

		return target instanceof MaxiPart || target instanceof LivingEntity && target.isPickable();
	}

	// --- Rechargement ---------------------------------------------------------------------------------

	private static int crystals(ServerPlayer player) {
		int count = 0;

		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
			if (player.getInventory().getItem(slot).is(Olivine.RAW))
				count += player.getInventory().getItem(slot).getCount();

		return count;
	}

	private static void startReload(ServerPlayer player) {
		Hand hand = HANDS.computeIfAbsent(player.getUUID(), id -> new Hand());
		ItemStack rifle = player.getMainHandItem();
		int now = player.level().getServer().getTickCount();

		if (hand.reload >= 0 || ammo(rifle) >= CELL || now < hand.nextShot - 1)
			return;

		if (!player.hasInfiniteMaterials() && crystals(player) == 0) {
			player.sendOverlayMessage(Component.translatable("message.spacecraft_mobs.laser_vide"));
			sound(player, SoundEvents.DISPENSER_FAIL, 0.6f, 1.6f);
			hand.nextShot = now + SHOT;
			return;
		}

		hand.reload = now;
		hand.rifle = rifle;
		tell(player, new Reload(player.getId(), true));
	}

	private static void reload(ServerPlayer player, Hand hand, int now) {
		int step = now - hand.reload;

		// Arme rangée, jetée ou échangée : rien n'est consommé.
		if (!player.isAlive() || player.getMainHandItem().getItem() != ITEM || step < INSERTED && player.getMainHandItem() != hand.rifle) {
			hand.reload = -1;
			hand.rifle = ItemStack.EMPTY;
			tell(player, new Reload(player.getId(), false));
			return;
		}

		switch (step) {
			case 9 -> sound(player, SoundEvents.IRON_TRAPDOOR_OPEN, 0.5f, 1.7f);
			case INSERTED -> {
				insert(player, hand.rifle);
				sound(player, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.6f, 1.5f);
				sound(player, SoundEvents.AMETHYST_CLUSTER_PLACE, 1f, 1.1f);
			}
			case 35 -> sound(player, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.6f, 1.8f);
			default -> {}
		}

		if (step >= RELOAD) {
			hand.reload = -1;
			hand.rifle = ItemStack.EMPTY;
		}
	}

	/** Un cristal par tir remis dans la cellule, dans la limite de ce que le joueur possède. */
	private static void insert(ServerPlayer player, ItemStack rifle) {
		int missing = CELL - ammo(rifle), taken = 0;

		if (player.hasInfiniteMaterials())
			taken = missing;
		else
			for (int slot = 0; slot < player.getInventory().getContainerSize() && taken < missing; slot++) {
				ItemStack stack = player.getInventory().getItem(slot);

				if (stack.is(Olivine.RAW)) {
					int part = Math.min(missing - taken, stack.getCount());
					stack.shrink(part);
					taken += part;
				}
			}

		rifle.set(AMMO, ammo(rifle) + taken);
	}
}
