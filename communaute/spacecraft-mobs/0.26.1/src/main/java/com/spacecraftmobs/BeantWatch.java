package com.spacecraftmobs;

import com.spacecraftmobs.compat.Hulls;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Apparitions du Béant et suivi de ceux qui sont là. */
public final class BeantWatch {
	/** Un tirage toutes les 10 minutes passées seul à bord, 5 % de chance à chaque fois. */
	public static final int DRAW_EVERY = 12000;
	public static final float CHANCE = 0.05f;
	/** Seul : aucun autre joueur à moins de tant de blocs. */
	private static final double ALONE = 256;
	/** Au-delà (blocs par tick), le vaisseau le dépasserait aussitôt : l'apparition attend qu'il ralentisse. */
	private static final double CRUISE = 0.6;

	/** Le client signale au serveur que ce Béant est à l'écran. */
	public record Seen(int entity) implements CustomPacketPayload {
		public static final Type<Seen> TYPE = new Type<>(SpaceCraftMobs.id("beant_vu"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Seen> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Seen::entity, Seen::new);

		@Override
		public Type<Seen> type() {
			return TYPE;
		}
	}

	private static final class Solitude {
		int ticks;
		boolean due;
	}

	private static final Map<UUID, Solitude> SOLITUDE = new HashMap<>();
	private static final Set<Beant> LIVING = new LinkedHashSet<>(), UNLOADED = new LinkedHashSet<>();

	private BeantWatch() {}

	static void initialize() {
		PayloadTypeRegistry.serverboundPlay().register(Seen.TYPE, Seen.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Seen.TYPE, (seen, context) -> {
			if (context.player().level().getEntity(seen.entity()) instanceof Beant beant)
				beant.noticed(context.player());
		});

		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Beant beant)
				LIVING.add(beant);
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			// Chunk déchargé : retiré pour de bon au tick suivant, pour qu'il ne revienne pas avec le chunk.
			if (entity instanceof Beant beant && LIVING.remove(beant) && !beant.isRemoved())
				UNLOADED.add(beant);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			LIVING.clear();
			UNLOADED.clear();
			SOLITUDE.clear();
		});
		ServerTickEvents.END_LEVEL_TICK.register(BeantWatch::tick);
	}

	/** Distance d'affichage réelle de ce joueur, en chunks. */
	static int viewDistance(ServerPlayer player) {
		return Mth.clamp(player.requestedViewDistance(), 2, Math.max(2, player.level().getServer().getPlayerList().getViewDistance()));
	}

	/** Le plus loin possible sans que la brume de la distance d'affichage ne le cache. */
	static double distance(ServerPlayer player) {
		return Math.clamp(viewDistance(player) * 16 * 0.72, 64, 368);
	}

	private static void tick(ServerLevel level) {
		if (!UNLOADED.isEmpty()) {
			for (Beant beant : List.copyOf(UNLOADED))
				beant.discard();

			UNLOADED.clear();
		}

		if (!LIVING.isEmpty())
			for (Beant beant : List.copyOf(LIVING))
				if (beant.level() == level && !beant.isRemoved())
					beant.watch(level);

		if (level.players().isEmpty() || !Hulls.inSpace(level))
			return;

		for (ServerPlayer player : level.players()) {
			if (!alone(level, player)) {
				SOLITUDE.remove(player.getUUID());
				continue;
			}

			// Sorti un instant du vaisseau : le compte s'arrête, sans repartir de zéro.
			if (!Hulls.aboard(player))
				continue;

			Solitude solitude = SOLITUDE.computeIfAbsent(player.getUUID(), id -> new Solitude());

			if (!solitude.due && ++solitude.ticks >= DRAW_EVERY) {
				solitude.ticks = 0;
				solitude.due = level.getRandom().nextFloat() < CHANCE && !haunted(player);
			}

			// Tirage gagné : il apparaît dès qu'il a la place et que le vaisseau est assez lent.
			if (solitude.due && level.getGameTime() % 10 == 0 && Hulls.aboardSpeed(player) < CRUISE && appear(level, player) != null)
				solitude.due = false;
		}
	}

	/** Aucun autre joueur à bord ni aux alentours (les spectateurs ne comptent pas). */
	static boolean alone(ServerLevel level, ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive())
			return false;

		for (ServerPlayer other : level.players())
			if (other != player && !other.isSpectator() && other.distanceToSqr(player) < ALONE * ALONE)
				return false;

		return true;
	}

	/** Un Béant est-il déjà là pour ce joueur ? */
	private static boolean haunted(ServerPlayer player) {
		for (Beant beant : LIVING)
			if (beant.level() == player.level() && beant.distanceToSqr(player) < 512 * 512)
				return true;

		return false;
	}

	/** Le fait apparaître au loin, de préférence là où le joueur peut le voir par une vitre sans l'avoir déjà en face. */
	public static @Nullable Beant appear(ServerLevel level, ServerPlayer player) {
		RandomSource random = level.getRandom();
		Vec3 eye = player.getEyePosition(), best = null;
		double distance = distance(player);

		for (int i = 0; i < 48; i++) {
			// De 35° à 180° du regard, à peu près à la même hauteur.
			float yaw = player.getYHeadRot() + (random.nextBoolean() ? 1 : -1) * Mth.lerp(random.nextFloat(), 35, 180);
			Vec3 head = eye.add(Vec3.directionFromRotation(Mth.lerp(random.nextFloat(), -14, 10), yaw).scale(distance));

			if (!clear(level, eye, head, distance / 6))
				continue;

			if (best == null)
				best = head;

			if (Hulls.seesOut(level, eye, head)) {
				best = head;
				break;
			}
		}

		if (best == null || !(SpaceCraftMobs.TYPES.get(MobKind.BEANT).create(level, EntitySpawnReason.EVENT) instanceof Beant beant))
			return null;

		beant.settle(best, eye);
		float yaw = Beant.towards(best, eye)[0];
		beant.snapTo(beant.getX(), beant.getY(), beant.getZ(), yaw, 0);
		beant.setYBodyRot(yaw);
		beant.setYHeadRot(yaw);
		return level.addFreshEntity(beant) ? beant : null;
	}

	/** Chunks chargés, rien autour de lui, et aucun astéroïde entre lui et le joueur. */
	private static boolean clear(ServerLevel level, Vec3 eye, Vec3 head, double radius) {
		if (level.isOutsideBuildHeight(BlockPos.containing(head)) || !Hulls.openSpace(level, eye, head))
			return false;

		for (int x = -1; x <= 1; x++)
			for (int y = -1; y <= 1; y++)
				for (int z = -1; z <= 1; z++) {
					BlockPos pos = BlockPos.containing(head.add(x * radius, y * radius, z * radius));

					if (!level.hasChunkAt(pos) || !level.getBlockState(pos).isAir())
						return false;
				}

		return !Hulls.anyShip(level, AABB.ofSize(head, 2 * radius, 2 * radius, 2 * radius));
	}
}
