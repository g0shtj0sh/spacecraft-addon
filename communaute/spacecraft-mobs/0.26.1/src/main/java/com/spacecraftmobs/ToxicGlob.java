package com.spacecraftmobs;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import com.spacecraftmobs.compat.Hulls;
import com.spacecraftmobs.compat.Hulls.Surface;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Poison lancé par un Pallastre : petit crachat, ou bombe qui éclate en zone et laisse une {@link ToxicPuddle}. */
public class ToxicGlob extends Projectile implements GeoEntity {
	public static final float SPIT_DAMAGE = 3, BOMB_DAMAGE = 6, BLAST_DAMAGE = 3;
	/** Rayon de l'éclatement de la bombe, en blocs. */
	public static final double BLAST = 3;
	private static final int LIFE = 100;
	/** Vitesse en blocs par tick quand elle suit sa cible : dans l'espace, un peu plus que le jetpack à fond (1). */
	private static final double SPIT_SPEED = 1.15, BOMB_SPEED = 0.85, SPIT_SPACE = 1.4, BOMB_SPACE = 1.2;
	/** Virage le plus serré, en degrés par tick : un écart brusque au dernier moment la fait passer à côté, puis elle revient. */
	private static final double SPIT_TURN = 10, BOMB_TURN = 8;
	/** Identifiant de la cible suivie, -1 s'il n'y en a pas. Connu du client, qui calcule la même course. */
	private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(ToxicGlob.class, EntityDataSerializers.INT);
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final boolean bomb;

	public ToxicGlob(EntityType<? extends ToxicGlob> type, Level level, boolean bomb) {
		super(type, level);
		this.bomb = bomb;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(TARGET, -1);
	}

	/** Téléguidée : elle suit cette cible jusqu'à toucher quelque chose. */
	void chase(@Nullable LivingEntity target) {
		this.entityData.set(TARGET, target == null ? -1 : target.getId());
	}

	private @Nullable LivingEntity chased() {
		int id = this.entityData.get(TARGET);
		return id >= 0 && level().getEntity(id) instanceof LivingEntity living && Toxic.harms(living) && !(living instanceof Player player && player.isCreative()) ? living : null;
	}

	/** Vitesse de croisière quand elle suit une cible. */
	double cruise() {
		return Hulls.inSpace(level()) ? this.bomb ? BOMB_SPACE : SPIT_SPACE : this.bomb ? BOMB_SPEED : SPIT_SPEED;
	}

	/** Tourne vers le corps de sa cible, sans dépasser son virage le plus serré. */
	private Vec3 steer(Vec3 motion, LivingEntity target) {
		Vec3 to = target.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
		double speed = Mth.lerp(0.25, motion.length(), cruise());

		if (to.lengthSqr() < 1e-4 || motion.lengthSqr() < 1e-6)
			return motion;

		Vec3 way = motion.normalize(), wanted = to.normalize();
		double angle = Math.acos(Mth.clamp(way.dot(wanted), -1, 1)), most = Math.toRadians(this.bomb ? BOMB_TURN : SPIT_TURN);

		if (angle <= most)
			return wanted.scale(speed);

		Vec3 side = wanted.subtract(way.scale(way.dot(wanted)));

		// Cible exactement derrière : n'importe quel côté convient.
		if (side.lengthSqr() < 1e-8)
			side = Math.abs(way.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(-way.z, 0, way.x);

		return way.scale(Math.cos(most)).add(side.normalize().scale(Math.sin(most))).normalize().scale(speed);
	}

	/** Pesanteur sur une planète, sauf quand elle suit une cible ; le mod l'annule dans l'espace. */
	@Override
	protected double getDefaultGravity() {
		return this.entityData.get(TARGET) >= 0 ? 0 : this.bomb ? 0.05 : 0.012;
	}

	/** Vitesse de départ pour arriver sur {@code to} en {@code ticks}, pesanteur comprise. */
	public Vec3 aim(Vec3 to, int ticks) {
		return to.subtract(position().add(0, getBbHeight() / 2, 0)).scale(1.0 / ticks).add(0, getGravity() * (ticks - 1) / 2, 0);
	}

	@Override
	public void tick() {
		super.tick();
		HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);

		if (hit.getType() != HitResult.Type.MISS || this.tickCount > LIFE) {
			if (level() instanceof ServerLevel level)
				splash(level, hit);

			// Côté client, on attend que le serveur la retire.
			setDeltaMovement(Vec3.ZERO);
			return;
		}

		LivingEntity target = chased();

		// Cible morte ou partie : elle retombe comme une boule ordinaire.
		if (target == null && this.entityData.get(TARGET) >= 0 && !level().isClientSide())
			chase(null);

		Vec3 motion = target == null ? getDeltaMovement() : steer(getDeltaMovement(), target);
		setPos(position().add(motion));
		setDeltaMovement(motion.add(0, -getGravity(), 0));
		updateRotation();

		if (level().isClientSide()) {
			for (int i = 0; i < (this.bomb ? 3 : 1); i++)
				level().addParticle(Toxic.DROP, getRandomX(0.6), getRandomY(), getRandomZ(0.6), motion.x * 0.15, motion.y * 0.15, motion.z * 0.15);
		}
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		return Toxic.harms(entity) && super.canHitEntity(entity);
	}

	private void splash(ServerLevel level, HitResult hit) {
		boolean missed = hit.getType() == HitResult.Type.MISS;
		Vec3 at = missed ? getBoundingBox().getCenter() : hit.getLocation();
		LivingEntity owner = getOwner() instanceof LivingEntity living ? living : null;
		LivingEntity victim = hit instanceof EntityHitResult touched && touched.getEntity() instanceof LivingEntity living ? living : null;

		if (victim != null && victim.hurtServer(level, damageSources().mobProjectile(this, owner), this.bomb ? BOMB_DAMAGE : SPIT_DAMAGE))
			Toxic.poison(victim, this.bomb ? 160 : 60, 0, owner);

		if (this.bomb) {
			// L'impact est contre la surface : on regarde qui est à découvert depuis un peu plus haut.
			Vec3 open = hit instanceof BlockHitResult block && !missed ? at.add(Hulls.surface(block).normal().scale(0.4)) : at;

			for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(BLAST), Toxic::harms)) {
				Vec3 middle = near.getBoundingBox().getCenter();

				if (near != victim && near.getBoundingBox().distanceToSqr(at) < BLAST * BLAST && Hulls.between(level, open, middle) == null
						&& near.hurtServer(level, damageSources().mobProjectile(this, owner), BLAST_DAMAGE))
					Toxic.poison(near, 90, 0, owner); // Une demi-seconde de plus : le premier dégât tomberait sinon pendant l'invulnérabilité du coup.
			}

			Toxic.burst(level, at, 60, 0.35, 0.42);
			level.playSound(null, at.x, at.y, at.z, MobSounds.ECLATE, SoundSource.HOSTILE, 1.6f, 0.95f + this.random.nextFloat() * 0.1f);
			ToxicPuddle.spill(level, landing(level, hit, at, victim), at, owner);
		}
		else {
			Toxic.burst(level, at, 18, 0.12, 0.22);
			level.playSound(null, at.x, at.y, at.z, MobSounds.GOUTTE, SoundSource.HOSTILE, 1f, 0.9f + this.random.nextFloat() * 0.25f);
		}

		discard();
	}

	/** Où la flaque se pose : la surface touchée, sinon le sol sous l'impact ; null dans le vide. */
	private @Nullable Surface landing(ServerLevel level, HitResult hit, Vec3 at, @Nullable LivingEntity victim) {
		boolean space = Hulls.inSpace(level);
		Surface touched = hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? Hulls.surface(block) : null;

		// Sur une planète, le poison coule d'un mur jusqu'au sol ; dans l'espace, il reste où il colle.
		if (touched != null && (space || touched.normal().y > 0.7))
			return touched;

		Vec3 from = victim != null ? new Vec3(victim.getX(), victim.getY() + 0.3, victim.getZ()) : touched != null ? at.add(touched.normal().scale(0.4)) : at;
		Surface below = Hulls.between(level, from, from.add(0, space ? -3 : -16, 0));
		return below != null ? below : touched;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128 * 128;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		RawAnimation fly = RawAnimation.begin().thenLoop(this.bomb ? "animation.bombe_toxique.vol" : "animation.crachat_toxique.vol");
		controllers.add(new AnimationController<ToxicGlob>("vol", 0, state -> state.setAndContinue(fly)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}
}
