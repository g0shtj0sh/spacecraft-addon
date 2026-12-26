package com.spacecraftmobs;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.spacecraftmobs.compat.Hulls;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Le Béant : loin, immobile, il fixe le joueur. Une minute après avoir été vu, ou si on s'approche trop, le trou noir s'ouvre derrière lui.
 * Il est suivi par {@link BeantWatch} et non par son propre tick : à cette distance, il est souvent hors de la zone simulée.
 */
public class Beant extends SpaceMob {
	/** Hauteur du centre de la tête dans le modèle, en blocs à la taille 1. */
	public static final double EYE = 6.25;
	/** Distance pour une taille de 1 : il paraît aussi grand quelle que soit la distance d'affichage. */
	private static final double SIZE = 40;
	/** Temps qui lui reste une fois vu, et durée de la fermeture, en ticks. */
	public static final int STAY = 1200, CLOSING = 240;
	/** Part de la distance de départ sous laquelle il s'en va, et distance minimale dans tous les cas. */
	private static final double TOO_CLOSE = 0.6, NEVER_CLOSER = 48;

	private static final EntityDataAccessor<Boolean> LEAVING = SynchedEntityData.defineId(Beant.class, EntityDataSerializers.BOOLEAN);
	private static final RawAnimation STARE = RawAnimation.begin().thenLoop("animation.beant.idle"), LEAVE = RawAnimation.begin().thenPlayAndHold("animation.beant.despawn");

	/** Côté client : est-il visible à l'écran en ce moment ? Posé par le code client. */
	public static @Nullable Predicate<Beant> sight;
	/** Côté client : préviens le serveur qu'il a été vu. */
	public static java.util.function.@Nullable Consumer<Beant> report;
	private int looked;
	private boolean reported;

	private double tooClose = -1;
	/** Ticks depuis qu'il a été vu, ou -1 ; ticks depuis le début de la fermeture ; ticks sans personne à portée. */
	private int seen = -1, closing, alone;
	private @Nullable BlackHole hole;

	public Beant(EntityType<? extends SpaceMob> type, Level level, MobKind kind) {
		super(type, level, kind);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(LEAVING, false);
	}

	public boolean leaving() {
		return this.entityData.get(LEAVING);
	}

	public boolean seen() {
		return this.seen >= 0;
	}

	/** Centre de la tête. */
	public Vec3 gaze() {
		return position().add(0, EYE * getScale(), 0);
	}

	/** Le pose avec la tête en {@code head}, à la taille qui convient à cette distance. */
	void settle(Vec3 head, Vec3 viewer) {
		double scale = Math.clamp(head.distanceTo(viewer) / SIZE, 1.5, 12);
		getAttribute(Attributes.SCALE).setBaseValue(scale);
		setPos(head.x, head.y - EYE * scale, head.z);
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor accessor, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
		SpawnGroupData result = super.finalizeSpawn(accessor, difficulty, reason, data);

		// Avec l'œuf : droit devant, à la distance où il apparaît d'habitude.
		if (reason == EntitySpawnReason.SPAWN_ITEM_USE && accessor.getLevel().getNearestPlayer(this, 512) instanceof ServerPlayer player) {
			Vec3 eye = player.getEyePosition();
			settle(eye.add(Vec3.directionFromRotation(0, player.getYRot()).scale(BeantWatch.distance(player))), eye);
		}

		return result;
	}

	/** Un joueur l'a vu : le compte à rebours commence, une seule fois. */
	public void noticed(ServerPlayer player) {
		if (this.seen < 0 && player.level() == level() && inView(player))
			this.seen = 0;
	}

	private boolean inView(ServerPlayer player) {
		double range = BeantWatch.viewDistance(player) * 16 + 16;
		return player.position().subtract(position()).horizontalDistanceSqr() < range * range;
	}

	/** Appelé à chaque tick du monde par {@link BeantWatch}. */
	void watch(ServerLevel level) {
		if (!Hulls.inSpace(level)) {
			if (level.getNearestPlayer(this, 512) instanceof ServerPlayer player)
				player.sendOverlayMessage(Component.translatable("message.spacecraft_mobs.beant_espace"));

			discard();
			return;
		}

		if (leaving()) {
			if (++this.closing >= CLOSING)
				discard();

			return;
		}

		double nearest = Double.MAX_VALUE;
		boolean watched = false;

		for (ServerPlayer player : level.players()) {
			if (player.isSpectator())
				continue;

			nearest = Math.min(nearest, player.getEyePosition().distanceTo(gaze()));
			watched |= inView(player);
		}

		// Plus personne ne l'a dans ses chunks : il n'existe plus, sans animation.
		if (watched)
			this.alone = 0;
		else if (++this.alone > 20) {
			discard();
			return;
		}

		if (this.tooClose < 0 && watched)
			this.tooClose = Math.max(NEVER_CLOSER, nearest * TOO_CLOSE);

		if (nearest < this.tooClose || this.seen >= 0 && ++this.seen > STAY)
			leave(level);
	}

	/** Ouvre le trou noir derrière lui. Les deux partent au même tick : leurs animations sont calées l'une sur l'autre. */
	private void leave(ServerLevel level) {
		this.entityData.set(LEAVING, true);
		this.needsSync = true;

		if (SpaceCraftMobs.TYPES.get(MobKind.TROU_NOIR).create(level, EntitySpawnReason.TRIGGERED) instanceof BlackHole opened) {
			opened.snapTo(getX(), getY(), getZ(), getYRot(), 0);
			opened.follow(getScale());
			level.addFreshEntity(opened);
			this.hole = opened;
		}

		// Volume supérieur à 1 : la portée. À trois fois la distance, il s'entend encore aux deux tiers.
		float reach = 0;

		for (ServerPlayer player : level.players())
			if (inView(player))
				reach = Math.max(reach, player.distanceTo(this));

		Vec3 head = gaze();
		level.playSound(null, head.x, head.y, head.z, MobSounds.BEANT_TROU_NOIR, SoundSource.HOSTILE, Math.max(4, 3 * reach / 16), 1);
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		super.remove(reason);

		if (this.hole != null && !level().isClientSide())
			this.hole.discard();
	}

	@Override
	public void tick() {
		super.tick();

		if (!level().isClientSide() || this.reported || sight == null || report == null)
			return;

		// Une demi-seconde à l'écran, pas un simple passage.
		this.looked = sight.test(this) ? this.looked + 1 : 0;

		if (this.looked >= 10) {
			this.reported = true;
			report.accept(this);
		}
	}

	/** Il n'est jamais gardé avec le monde : déchargé, il a disparu. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected boolean limited() {
		return false;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<Beant>("boucle", 0, state -> state.setAndContinue(leaving() ? LEAVE : STARE)));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("vu_depuis", this.seen);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.seen = input.getIntOr("vu_depuis", -1);
	}

	/** Trou noir : seul (avec l'œuf), il boucle ; ouvert par un Béant, il joue une fois et le suit. */
	public static class BlackHole extends SpaceMob {
		private static final EntityDataAccessor<Boolean> FOLLOWS = SynchedEntityData.defineId(BlackHole.class, EntityDataSerializers.BOOLEAN);
		private static final RawAnimation LOOP = RawAnimation.begin().thenLoop("animation.trou_noir.despawn"), ONCE = RawAnimation.begin().thenPlayAndHold("animation.trou_noir.despawn");

		public BlackHole(EntityType<? extends SpaceMob> type, Level level, MobKind kind) {
			super(type, level, kind);
		}

		@Override
		protected void defineSynchedData(SynchedEntityData.Builder builder) {
			super.defineSynchedData(builder);
			builder.define(FOLLOWS, false);
		}

		private void follow(float scale) {
			this.entityData.set(FOLLOWS, true);
			getAttribute(Attributes.SCALE).setBaseValue(scale);
		}

		public boolean follows() {
			return this.entityData.get(FOLLOWS);
		}

		@Override
		public boolean shouldBeSaved() {
			return !follows() && super.shouldBeSaved();
		}

		@Override
		protected boolean limited() {
			return !follows();
		}

		@Override
		public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
			controllers.add(new AnimationController<BlackHole>("boucle", 0, state -> state.setAndContinue(follows() ? ONCE : LOOP)));
		}
	}

	/** Angles (lacet, tangage) pour regarder un point, dans la convention de Minecraft. */
	public static float[] towards(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from);
		return new float[] {(float)Math.toDegrees(Math.atan2(-way.x, way.z)), (float)-Math.toDegrees(Mth.atan2(way.y, way.horizontalDistance()))};
	}
}
