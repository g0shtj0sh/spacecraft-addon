package com.spacecraftmobs;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.spacecraftmobs.compat.Hulls;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Pallastre : marche sur une planète, vole dans l'espace. Il garde ses distances et attaque au poison : un crachat rapide, et de temps en temps
 * un déluge, chargé 1,5 seconde, qui éclate en zone et laisse une flaque. De tout près, il écrase ses griffes.
 */
public class Pallastre extends SpaceMob implements Enemy {
	/** Distance à laquelle il repère un joueur, puis celle à laquelle il l'oublie. */
	public static final double SIGHT = 28, FORGET = 44;
	/** Durées des animations et instant où l'attaque part, en ticks. */
	public static final int SPIT_LENGTH = 18, SPIT_AT = 8, FLOOD_LENGTH = 48, FLOOD_AT = 30, CLAW_LENGTH = 35, CLAW_AT = 16;
	/** Repos entre deux attaques, en ticks. */
	public static final double HEALTH = 28, ARMOR = 4;
	private static final int SPIT_REST = 52, FLOOD_REST = 180, CLAW_REST = 30;
	private static final double SPIT_RANGE = 22, FLOOD_RANGE = 20, CLAW_RANGE = 2.6;
	private static final float CLAW_DAMAGE = 5;
	private static final double WALK = 0.09, FLY = 0.2;

	public static final byte IDLE = 0, MOVE = 1, SPIT = 2, FLOOD = 3, CLAW = 4;
	private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(Pallastre.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(Pallastre.class, EntityDataSerializers.BOOLEAN);

	private static final String A = "animation.pallastre.";
	private static final RawAnimation A_IDLE = RawAnimation.begin().thenLoop(A + "ground_idle"), A_WALK = RawAnimation.begin().thenLoop(A + "ground_walk"), A_FLY = RawAnimation.begin().thenLoop(A + "air_fly");
	private static final RawAnimation[] A_ATTACK = {once("crachat"), once("deluge"), once("physical")}, A_AIR = {once("air_crachat"), once("air_deluge"), once("air_physical")};

	private int clock, spitRest = 20, floodRest = 60, clawRest;
	private int wander, side = 1;
	private float heading = Float.NaN;
	private boolean sees;
	/** Dernière place connue de la cible et sa vitesse, mesurée d'un tick à l'autre. */
	private Vec3 aim = Vec3.ZERO, aimSpeed = Vec3.ZERO;

	/** Distance à laquelle il s'éloigne de son affleurement d'olivine en promenade. */
	private static final double ROAM = 9;
	/** Affleurement qu'il garde ; null pour un Pallastre sorti d'un œuf. */
	private @Nullable Vec3 home;

	public void settle(Vec3 home) {
		this.home = home;
	}

	@Override
	public void die(DamageSource source) {
		boolean alive = !this.dead;
		super.die(source);

		// Un gardien tué sera relevé, voir Vigil.
		if (alive && this.dead && this.home != null && level() instanceof ServerLevel level)
			Vigil.fell(level, this.home);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);

		if (this.home != null)
			output.store("affleurement", Vec3.CODEC, this.home);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);

		// Les Pallastres d'avant la 0.26.1 ont été enregistrés avec 40 PV et 6 d'armure.
		var health = getAttribute(Attributes.MAX_HEALTH);
		var armor = getAttribute(Attributes.ARMOR);

		if (health.getBaseValue() == 40 && armor.getBaseValue() == 6) {
			health.setBaseValue(HEALTH);
			armor.setBaseValue(ARMOR);
			setHealth(Math.min(getHealth(), getMaxHealth()));
		}
		this.home = input.read("affleurement", Vec3.CODEC).orElse(null);
	}

	private static RawAnimation once(String name) {
		return RawAnimation.begin().thenPlayAndHold(A + name);
	}

	public Pallastre(EntityType<? extends SpaceMob> type, Level level, MobKind kind) {
		super(type, level, kind);
		this.noPhysics = false;
	}

	public byte state() {
		return this.entityData.get(STATE);
	}

	public boolean flying() {
		return this.entityData.get(FLYING);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(STATE, IDLE);
		builder.define(FLYING, false);
	}

	@Override
	protected boolean inert() {
		return false;
	}

	// --- Vie --------------------------------------------------------------------------------------------

	@Override
	public void tick() {
		super.tick();

		if (isRemoved() || !isAlive())
			return;

		if (level() instanceof ServerLevel level) {
			if (!isNoAi())
				live(level);
		}
		else if (state() == FLOOD)
			gather();
	}

	private void live(ServerLevel level) {
		boolean space = Hulls.inSpace(level);

		if (flying() != space)
			this.entityData.set(FLYING, space);

		LivingEntity target = watch(level);
		this.spitRest--;
		this.floodRest--;
		this.clawRest--;

		if (state() >= SPIT)
			attack(level, target);
		else if (target != null && this.sees)
			choose(level, target);

		if (space)
			fly(level, target);
		else
			walk(level, target);
	}

	/** Trouve et suit sa cible : qui le frappe, sinon le joueur le plus proche qu'il voit. */
	private @Nullable LivingEntity watch(ServerLevel level) {
		LivingEntity target = getTarget();

		if (getLastHurtByMob() instanceof LivingEntity attacker && attacker != target && valid(level, attacker) && this.tickCount - getLastHurtByMobTimestamp() < 20) {
			target = attacker;
			this.aim = target.position();
		}

		if (target != null && (!valid(level, target) || distanceToSqr(target) > FORGET * FORGET))
			target = null;

		boolean look = (this.tickCount + getId()) % 5 == 0;

		if (target == null && look && (this.tickCount + getId()) % 20 == 0) {
			target = level.getNearestPlayer(getX(), getY(), getZ(), SIGHT, player -> player instanceof LivingEntity living && valid(level, living) && clear(level, living));

			if (target != null)
				this.aim = target.position();
		}

		if (target == null)
			this.sees = false;
		else {
			if (look)
				this.sees = clear(level, target);

			this.aimSpeed = this.aimSpeed.lerp(target.position().subtract(this.aim), 0.4);
			this.aim = target.position();
		}

		if (target != getTarget())
			setTarget(target);

		return target;
	}

	private boolean valid(ServerLevel level, LivingEntity target) {
		return Toxic.harms(target) && target.level() == level && level.getDifficulty() != Difficulty.PEACEFUL && !(target instanceof Player player && player.isCreative());
	}

	private boolean clear(ServerLevel level, LivingEntity target) {
		Vec3 eye = position().add(0, 1, 0);
		return Hulls.between(level, eye, target.getBoundingBox().getCenter()) == null || Hulls.between(level, eye, target.getEyePosition()) == null;
	}

	// --- Attaques ---------------------------------------------------------------------------------------

	private void choose(ServerLevel level, LivingEntity target) {
		double distance = Math.sqrt(target.getBoundingBox().distanceToSqr(position().add(0, 0.8, 0)));
		// Il se tourne d'abord vers sa cible.
		boolean facing = Math.abs(Mth.wrapDegrees(yaw(target.position()) - getYRot())) < 35;

		if (!facing)
			return;

		if (distance < CLAW_RANGE && this.clawRest <= 0)
			start(CLAW);
		else if (distance > 3.5 && distance < FLOOD_RANGE && this.floodRest <= 0) {
			start(FLOOD);
			playSound(MobSounds.CHARGE, 1.4f, 1);
		}
		else if (distance < SPIT_RANGE && this.spitRest <= 0)
			start(SPIT);
	}

	private void start(byte state) {
		this.clock = 0;
		this.entityData.set(STATE, state);
	}

	private void attack(ServerLevel level, @Nullable LivingEntity target) {
		byte state = state();
		this.clock++;

		if (state == SPIT && this.clock == SPIT_AT) {
			shoot(level, target, false);
			playSound(MobSounds.CRACHE, 1.1f, 0.92f + this.random.nextFloat() * 0.16f);
		}
		else if (state == FLOOD && this.clock == FLOOD_AT) {
			shoot(level, target, true);
			playSound(MobSounds.LANCE, 1.7f, 1);
			// Le souffle le repousse un peu en apesanteur.
			if (flying())
				setDeltaMovement(getDeltaMovement().subtract(getLookAngle().scale(0.25)));
		}
		else if (state == CLAW && this.clock == CLAW_AT) {
			AABB reach = getBoundingBox().move(getLookAngle().multiply(1, 0, 1).normalize().scale(1.4)).inflate(0.6, 0.5, 0.6);

			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, reach, Toxic::harms))
				victim.hurtServer(level, damageSources().mobAttack(this), CLAW_DAMAGE);
		}

		if (this.clock >= (state == SPIT ? SPIT_LENGTH : state == FLOOD ? FLOOD_LENGTH : CLAW_LENGTH)) {
			this.entityData.set(STATE, IDLE);

			if (state == FLOOD)
				this.floodRest = FLOOD_REST + this.random.nextInt(60);
			else if (state == CLAW)
				this.clawRest = CLAW_REST;

			this.spitRest = Math.max(this.spitRest, SPIT_REST + this.random.nextInt(12));
		}
	}

	/** Centre de la boule dans sa gueule, relevé sur les animations à l'instant du lâcher, tête inclinée comprise. */
	public Vec3 mouth(boolean flood) {
		double y = flying() ? flood ? MOUTH_FLOOD_AIR : MOUTH_SPIT_AIR : flood ? MOUTH_FLOOD : MOUTH_SPIT, z = flood ? 1.28 : 1.45;
		// La tête tourne autour du cou.
		double neck = flying() ? 1.125 : 0.75, pitch = Math.toRadians(-getXRot()), up = y - neck, front = z - 0.56;
		double turnedUp = up * Math.cos(pitch) + front * Math.sin(pitch), turnedFront = front * Math.cos(pitch) - up * Math.sin(pitch);
		double yaw = Math.toRadians(getYRot());
		return position().add(new Vec3(-Math.sin(yaw) * (turnedFront + 0.56), neck + turnedUp, Math.cos(yaw) * (turnedFront + 0.56)).scale(getScale()));
	}

	private static final double MOUTH_SPIT = 0.48, MOUTH_SPIT_AIR = 0.77, MOUTH_FLOOD = 0.45, MOUTH_FLOOD_AIR = 0.7;

	private void shoot(ServerLevel level, @Nullable LivingEntity target, boolean flood) {
		ToxicGlob glob = new ToxicGlob(flood ? Toxic.BOMB : Toxic.SPIT, level, flood);
		Vec3 from = mouth(flood);
		// Gueule contre un mur : la boule part de devant ses yeux plutôt que de l'autre côté.
		var wall = Hulls.between(level, position().add(0, 0.9, 0), from);

		if (wall != null)
			from = wall.point().add(wall.normal().scale(0.4));

		glob.setOwner(this);
		glob.chase(target);
		glob.setPos(from.x, from.y - glob.getBbHeight() / 2, from.z);

		// Le crachat vise le corps, un peu en avance ; le déluge vise les pieds. Ensuite, les deux suivent leur cible.
		Vec3 to = target == null ? this.aim.add(0, 0.5, 0) : flood ? target.position().add(0, flying() ? target.getBbHeight() / 2 : 0.1, 0) : target.getBoundingBox().getCenter();
		int ticks = Math.max(flood ? 7 : 3, (int)Math.round(to.distanceTo(from) / glob.cruise()));

		if (!flood) {
			Vec3 lead = this.aimSpeed.scale(0.7 * ticks);
			to = to.add(lead.lengthSqr() > 36 ? lead.normalize().scale(6) : lead).offsetRandom(this.random, 0.35f);
		}

		Vec3 speed = glob.aim(to, ticks);
		glob.setDeltaMovement(speed);
		// Déjà tournée dans le bon sens : sinon elle pivoterait pendant ses premiers ticks.
		glob.setYRot((float)Math.toDegrees(Math.atan2(speed.x, speed.z)));
		glob.setXRot((float)Math.toDegrees(Math.atan2(speed.y, speed.horizontalDistance())));
		level.addFreshEntity(glob);
		Toxic.burst(level, from, flood ? 26 : 8, 0.12, flood ? 0.3 : 0.14);
	}

	/** Client : le poison de l'air est aspiré vers la gueule pendant la charge. */
	private void gather() {
		if (++this.clock > FLOOD_AT - 6)
			return;

		Vec3 mouth = mouth(true).subtract(getLookAngle().scale(-0.05));

		for (int i = 0; i < 1 + this.clock / 8; i++) {
			Vec3 out = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian()).normalize().scale(1.3 + this.random.nextDouble() * 0.5);
			level().addParticle(Toxic.DROP, mouth.x + out.x, mouth.y + out.y, mouth.z + out.z, out.x * -0.13, out.y * -0.13, out.z * -0.13);
		}
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);

		if (STATE.equals(accessor) && level().isClientSide())
			this.clock = 0;
	}

	// --- Déplacements -----------------------------------------------------------------------------------

	private float yaw(Vec3 to) {
		return (float)Math.toDegrees(Math.atan2(getX() - to.x, to.z - getZ()));
	}

	/** Se tourne vers sa cible, lentement pendant une charge : on peut le contourner. */
	private void face(@Nullable LivingEntity target, Vec3 motion) {
		if (target != null) {
			float turn = state() == FLOOD ? 5 : state() == CLAW ? 3 : 14;
			Vec3 to = target.getBoundingBox().getCenter().subtract(position().add(0, 0.8, 0));
			setYRot(Mth.approachDegrees(getYRot(), yaw(target.position()), turn));
			setXRot(Mth.approachDegrees(getXRot(), Mth.clamp((float)-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -35, 25), 6));
		}
		else {
			if (motion.horizontalDistanceSqr() > 1e-5)
				setYRot(Mth.approachDegrees(getYRot(), (float)Math.toDegrees(Math.atan2(-motion.x, motion.z)), 6));

			setXRot(Mth.approachDegrees(getXRot(), 0, 3));
		}

		this.yBodyRot = this.yHeadRot = getYRot();
	}

	/** Ni trop près, ni trop loin. */
	private Vec3 spacing(LivingEntity target, double near, double far) {
		Vec3 to = target.position().subtract(position());
		double distance = to.length();

		if (distance > far || !this.sees)
			return to.normalize();

		return distance < near && this.clawRest > 0 ? to.normalize().scale(-0.7) : Vec3.ZERO;
	}

	private void walk(ServerLevel level, @Nullable LivingEntity target) {
		Vec3 way = Vec3.ZERO;

		if (state() < SPIT) {
			if (target != null)
				way = spacing(target, 6, 13);
			else {
				if (--this.wander <= 0) {
					this.wander = 60 + this.random.nextInt(120);
					this.heading = this.random.nextInt(3) == 0 ? this.random.nextFloat() * Mth.TWO_PI : Float.NaN;
				}

				if (!Float.isNaN(this.heading))
					way = new Vec3(Math.cos(this.heading), 0, Math.sin(this.heading)).scale(0.6);
			}

			way = way.multiply(1, 0, 1);

			// Il s'arrête au bord d'un ravin ; en promenade, il fait aussi demi-tour devant un chunk plein.
			if (way.lengthSqr() > 1e-4 && onGround()) {
				BlockPos ahead = BlockPos.containing(position().add(way.normalize().scale(1.3)));

				if (level.noCollision(new AABB(ahead).expandTowards(0, -4, 0)) || target == null && this.tickCount % 20 == 0 && crowded(level, ahead)) {
					way = Vec3.ZERO;
					this.heading += Mth.PI;
				}
			}
		}

		Vec3 wanted = way.scale(WALK), motion = getDeltaMovement();
		double fall = isInWater() || isInLava() ? Math.min(motion.y + 0.03, 0.12) : (motion.y - 2 * Hulls.gravity(this)) * 0.98;

		// Devant un mur de plus d'un bloc, il grimpe comme une araignée.
		if (this.horizontalCollision && wanted != Vec3.ZERO && wanted.lengthSqr() > 1e-6)
			fall = 0.12;

		motion = new Vec3(Mth.lerp(0.3, motion.x, wanted.x), fall, Mth.lerp(0.3, motion.z, wanted.z));
		setDeltaMovement(motion);
		move(MoverType.SELF, motion);
		boolean moving = wanted.lengthSqr() > 1e-6;

		if (state() < SPIT)
			setCalm(moving ? MOVE : IDLE);

		face(target, wanted);
	}

	private boolean crowded(ServerLevel level, BlockPos ahead) {
		return (ahead.getX() >> 4 != getBlockX() >> 4 || ahead.getZ() >> 4 != getBlockZ() >> 4) && countInChunk(level, ahead, kind()) >= MAX_PER_CHUNK;
	}

	private void fly(ServerLevel level, @Nullable LivingEntity target) {
		Vec3 wanted;

		if (target != null) {
			wanted = spacing(target, 7, 14).scale(FLY);

			// À bonne distance, il tourne lentement autour, un peu au-dessus. Il freine pour attaquer.
			if (wanted == Vec3.ZERO || wanted.lengthSqr() < 1e-6) {
				if (this.horizontalCollision || this.random.nextInt(140) == 0)
					this.side = -this.side;

				Vec3 to = target.position().subtract(position());
				wanted = new Vec3(-to.z, 0, to.x).normalize().scale(0.06 * this.side).add(0, Math.clamp((to.y + 1.5) * 0.04, -0.08, 0.08), 0);
			}

			// La cible est souvent à bord d'un vaisseau qui avance.
			wanted = wanted.add(this.aimSpeed.lengthSqr() < 9 ? this.aimSpeed : Vec3.ZERO);

			if (state() == FLOOD)
				wanted = wanted.scale(0.35);
		}
		else {
			if (--this.wander <= 0) {
				this.wander = 120 + this.random.nextInt(200);
				this.aimSpeed = Vec3.ZERO;
				this.aim = new Vec3(this.random.nextGaussian(), this.random.nextGaussian() * 0.35, this.random.nextGaussian()).normalize().scale(0.05);
			}

			// Gardien : trop loin de son olivine, il y retourne, en contournant la roche s'il la touche.
			boolean blocked = this.horizontalCollision || this.verticalCollision;

			if (this.home != null && !blocked && this.wander % 20 == 0 && distanceToSqr(this.home) > ROAM * ROAM) {
				this.aimSpeed = Vec3.ZERO;
				this.aim = this.home.subtract(position()).normalize().scale(0.09);
			}

			if (this.home != null && blocked) {
				this.wander = 30 + this.random.nextInt(30);
				this.aim = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian()).normalize().scale(0.09);
			}
			else if (this.tickCount % 20 == 0 && crowded(level, BlockPos.containing(position().add(this.aim.normalize().scale(2)))) || blocked)
				this.aim = this.aim.reverse();

			wanted = this.aim.lengthSqr() < 0.01 ? this.aim : Vec3.ZERO;
		}

		Vec3 motion = getDeltaMovement().lerp(wanted, 0.12);
		setDeltaMovement(motion);
		move(MoverType.SELF, motion);

		if (state() < SPIT)
			setCalm(MOVE);

		face(target, motion);
	}

	private void setCalm(byte state) {
		if (state() != state)
			this.entityData.set(STATE, state);
	}

	// --- Divers -----------------------------------------------------------------------------------------

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	protected @Nullable SoundEvent getHurtSound(DamageSource source) {
		return MobSounds.PALLASTRE_BLESSE;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return MobSounds.PALLASTRE_MORT;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<Pallastre>("corps", 4, test -> {
			byte state = state();
			// Une attaque part tout de suite, sinon la boule sortirait avant l'image.
			test.controller().setTransitionTicks(state >= SPIT ? 1 : 4);
			test.controller().setAnimationSpeed(state == MOVE && !flying() ? walkSpeed() : 1);
			return test.setAndContinue(state >= SPIT ? (flying() ? A_AIR : A_ATTACK)[state - SPIT] : flying() ? A_FLY : state == MOVE ? A_WALK : A_IDLE);
		}));
	}

	/** La marche avance de 0,48 bloc par seconde : on la cale sur la vitesse réelle pour que les pattes ne glissent pas. */
	private double walkSpeed() {
		return Math.clamp(Math.hypot(getX() - this.xo, getZ() - this.zo) * 20 / 0.48, 0.8, 4);
	}
}
