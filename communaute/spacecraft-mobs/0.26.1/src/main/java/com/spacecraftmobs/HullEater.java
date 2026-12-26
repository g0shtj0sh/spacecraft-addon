package com.spacecraftmobs;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftmobs.compat.Hulls;
import com.spacecraftmobs.compat.Inhibitors;
import com.spacecraftmobs.compat.Hulls.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;


/**
 * Mangeur de coque : dans l'espace il dérive et vole, sur une planète il rampe, grimpe, et ne s'envole que pour rejoindre une coque à {@link #MAX_CLIMB} blocs de haut au plus. Il repère un vaisseau, ou des blocs de SpaceCraft posés sans être assemblés, s'y accroche et les ronge. Le jeune devient évolué après
 * {@link HullFood#EVOLVE_AT} blocs mangés ; l'évolué pond à chaque fois qu'il en a remangé autant. Déclaré hostile : les tourelles du mod lui tirent dessus.
 */
public class HullEater extends HullDweller implements Enemy {
	/** Distance à laquelle il repère une coque. */
	public static final double SIGHT = 64;
	/** Sur une planète, hauteur maximale d'une coque qu'il rejoint en volant. */
	public static final double MAX_CLIMB = 20;
	/** Une morsure toutes les 2 secondes ; les dents se referment au 12e tick de l'animation (32 ticks). */
	public static final int BITE_PERIOD = 40, BITE_HIT = 12, BITE_LENGTH = 32;
	public static final float YOUNG_BITE = 10, EVOLVED_BITE = 25;
	/** Vitesses en blocs par tick (x20 = blocs par seconde), jeune puis évolué. */
	private static final double FLY = 0.36, FLY_EVOLVED = 0.5, GROUND = 0.17, GROUND_EVOLVED = 0.22, CLIMB = 0.2;
	/** Ticks par bloc quand il rampe sur la coque. */
	private static final int HULL_STEP = 5, HULL_STEP_EVOLVED = 4;
	/** Temps pour ramper jusqu'au bloc suivant. */
	private static final int CRAWL = 12;
	private static final int DEATH_LENGTH = 40;
	/** Mangeurs accrochés en même temps à un vaisseau, ou à 24 blocs les uns des autres sur des blocs posés, jeunes et évolués confondus. */
	public static final int MAX_PER_SHIP = 10;

	public static final byte DRIFT = 0, HUNT = 1, HOLD = 2, BITE = 3, CRAWLING = 4, REST = 5;

	private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(HullEater.class, EntityDataSerializers.BYTE);
	private int eaten;
	private int clock;
	private int hunting;
	private Vec3 drift = Vec3.ZERO;
	private int driftTime;
	/** Bloc Minecraft mordu au tick précédent : le mod le casse en fin de tick. */
	private @Nullable BlockState pending;
	private int refused;
	/** Chemin sur la coque vers le bloc le plus nourrissant. */
	private Deque<Spot> path = new ArrayDeque<>();
	private boolean crawling, choosing;
	private int stepTime;
	/** Vaisseau visé depuis le sol, et celui qu'il n'a pas réussi à atteindre. */
	private @Nullable ShipEntity prey;
	private @Nullable UUID unreachable;
	private int giveUp, stuck, wander;
	/** Bloc posé visé depuis le sol, et l'endroit qu'il n'a pas réussi à atteindre. */
	private @Nullable Spot wall;
	private @Nullable Vec3 avoid;
	private int avoiding;
	private float heading;
	/** Envol vers une coque trop haute, sur une planète, et hauteur de départ. */
	private boolean rising;
	private double takeoff;

	public HullEater(EntityType<? extends SpaceMob> type, Level level, MobKind kind) {
		super(type, level, kind);
		this.noPhysics = false;
	}

	public boolean evolved() {
		return kind() == MobKind.MANGEUR_EVOLUE;
	}

	public int eaten() {
		return this.eaten;
	}

	public byte state() {
		return this.entityData.get(STATE);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(STATE, DRIFT);
	}

	// --- Vie ------------------------------------------------------------------------------------------

	@Override
	public double offset() {
		return 0.6;
	}

	@Override
	protected void serverStep(ServerLevel level) {
		if (this.avoiding > 0 && --this.avoiding == 0)
			this.avoid = null;

		if (holding())
			hold(level);
		else if (isNoAi())
			return;
		else if (Hulls.inSpace(level))
			fly(level);
		else if (keepRising())
			fly(level);
		else
			crawlOnGround(level);
	}

	@Override
	protected boolean holdsPlaced() {
		return true;
	}

	/** Mangeurs accrochés à ce vaisseau, sans compter celui-ci. */
	private int crowd(ShipEntity ship) {
		return Hulls.dwellers(ship, HullEater.class, other -> other != this).size();
	}

	private int crowd(Spot spot) {
		return Hulls.neighbours(spot, HullEater.class, other -> other != this).size();
	}

	public static boolean full(Spot spot) {
		return Hulls.neighbours(spot, HullEater.class, other -> true).size() >= MAX_PER_SHIP;
	}

	/** Bloc posé le plus proche où il a de la place, à moins de {@code range} et pas plus haut que {@code top}. */
	private @Nullable Spot placed(ServerLevel level, double range, double top) {
		// Relevés une seule fois : le test passe sur beaucoup de blocs.
		List<Vec3> others = level.getEntitiesOfClass(HullEater.class, AABB.ofSize(center(), 2 * range + 48, 2 * range + 48, 2 * range + 48),
				other -> other != this && other.isAlive() && other.holding() && other.shipId() == PLACED).stream().map(HullEater::center).toList();

		return Hulls.findPlaced(level, center(), range, spot -> {
			Vec3 at = spot.world();

			if (at.y > top || this.avoid != null && at.distanceToSqr(this.avoid) < 64)
				return false;

			int near = 0;

			for (Vec3 other : others)
				if (other.distanceToSqr(at) < 24 * 24 && ++near >= MAX_PER_SHIP)
					return false;

			return free(spot);
		});
	}

	/** Endroit hors d'atteinte : il n'y revient pas avant une minute. */
	private void shun(Spot spot) {
		this.avoid = spot.world();
		this.avoiding = 1200;
	}

	/** Un mangeur en approche garde sa place : personne d'autre ne la prend. */
	static boolean reserved(Level level, HullDweller seeker, Spot wanted) {
		return !level.getEntitiesOfClass(HullEater.class, AABB.ofSize(wanted.world(), 2 * SIGHT, 2 * SIGHT, 2 * SIGHT),
				other -> other != seeker && other.isAlive() && other.aimsAt(wanted)).isEmpty();
	}

	// --- Vol ------------------------------------------------------------------------------------------

	private void fly(ServerLevel level) {
		if (this.spot != null && (!this.spot.usable() || ++this.hunting > 600)) {
			if (this.hunting > 600 && this.spot.ship() == null)
				shun(this.spot);

			loseTarget();
		}

		if (this.spot == null && !this.rising && (this.tickCount + getId()) % 20 == 0 && level.getGameRules().get(GameRules.MOB_GRIEFING)) {
			this.spot = Hulls.find(level, center(), SIGHT, ship -> crowd(ship) < MAX_PER_SHIP, this::free);
			Spot placed = placed(level, this.spot == null ? SIGHT : Math.sqrt(this.spot.world().distanceToSqr(center())), Double.MAX_VALUE);

			if (placed != null)
				this.spot = placed;

			this.hunting = 0;
		}

		Vec3 wanted;

		if (this.spot != null) {
			Vec3 to = this.spot.world().add(this.spot.normal().scale(offset())).subtract(center());
			double distance = to.length();

			// Contre des blocs posés, son corps bute : il s'accroche d'un peu plus loin.
			if (distance < (this.spot.ship() == null ? 1.1 : 0.45)) {
				// Coque pleine entre-temps : il repart et cherche ailleurs.
				if (crowd(this.spot) < MAX_PER_SHIP && free(this.spot)) {
					attach(this.spot);
					return;
				}

				loseTarget();
				return;
			}

			double speed = Math.min(evolved() ? FLY_EVOLVED : FLY, distance);
			wanted = to.scale(speed / distance);

			// Tout près de la coque, il est entraîné avec elle.
			if (distance < 8)
				wanted = wanted.add(this.spot.velocity());

			setState(HUNT);
		}
		else {
			if (--this.driftTime <= 0) {
				this.driftTime = 100 + this.random.nextInt(200);
				this.drift = new Vec3(this.random.nextGaussian(), this.random.nextGaussian() * 0.35, this.random.nextGaussian()).normalize().scale(0.05);
			}

			// Chunk déjà plein : il fait demi-tour avant d'y entrer.
			BlockPos ahead = BlockPos.containing(position().add(this.drift.normalize().scale(2)));

			if (this.tickCount % 20 == 0 && (ahead.getX() >> 4 != getBlockX() >> 4 || ahead.getZ() >> 4 != getBlockZ() >> 4)
					&& countInChunk(level, ahead, kind()) >= MAX_PER_CHUNK)
				this.drift = this.drift.reverse();

			wanted = this.drift;
			setState(DRIFT);
		}

		Vec3 motion = getDeltaMovement().lerp(wanted, this.spot != null ? 0.35 : 0.05);
		setDeltaMovement(motion);
		move(MoverType.SELF, motion);

		if (this.horizontalCollision || this.verticalCollision)
			this.driftTime = Math.min(this.driftTime, 5);

		Vec3 look = this.spot != null ? this.spot.world().subtract(center()) : motion;

		if (look.lengthSqr() > 1e-6) {
			setYRot(Mth.approachDegrees(getYRot(), (float)Math.toDegrees(Math.atan2(-look.x, look.z)), 14));
			setXRot(Mth.approachDegrees(getXRot(), (float)-Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())), 6));
			this.yBodyRot = this.yHeadRot = getYRot();
		}
	}

	// --- Au sol, sur une planète ------------------------------------------------------------------------

	/** Poursuit-il son envol ? Coque perdue ou montée au-delà de la limite : il retombe. */
	private boolean keepRising() {
		if (this.rising && (this.spot == null || !this.spot.hull().alive() || this.spot.world().y - this.takeoff > MAX_CLIMB)) {
			this.rising = false;
			loseTarget();
		}

		return this.rising;
	}

	/** Décolle vers le vaisseau visé si sa coque est à portée de vol. */
	private boolean takeOff(ServerLevel level) {
		ShipEntity target = this.prey;
		Spot above = Hulls.find(level, center(), MAX_CLIMB + 8, ship -> ship == target && crowd(ship) < MAX_PER_SHIP, this::free);

		if (above == null || above.world().y - getY() > MAX_CLIMB)
			return false;

		riseTo(above);
		return true;
	}

	private void riseTo(Spot above) {
		this.spot = above;
		this.rising = true;
		this.takeoff = getY();
		this.hunting = 0;
		this.prey = null;
		this.wall = null;
		playSound(MobSounds.VOIX, 1f, pitch());
	}

	private void crawlOnGround(ServerLevel level) {
		this.spot = null;

		if (this.giveUp > 0 && --this.giveUp == 0)
			this.unreachable = null;

		if ((this.tickCount + getId()) % 20 == 0 && level.getGameRules().get(GameRules.MOB_GRIEFING)) {
			ShipEntity found = Hulls.nearest(level, center(), SIGHT, ship -> !ship.getUUID().equals(this.unreachable)
					&& ship.getWorldBounds().minY - getY() <= MAX_CLIMB && crowd(ship) < MAX_PER_SHIP);

			if (found != this.prey) {
				this.prey = found;
				this.hunting = this.stuck = 0;
			}

			// Des blocs posés plus près que le vaisseau : il va là d'abord.
			if (this.wall == null || !this.wall.usable()) {
				this.wall = placed(level, found == null ? SIGHT : Math.sqrt(found.getWorldBounds().distanceToSqr(center())), getY() + MAX_CLIMB);
				this.hunting = this.stuck = 0;
			}

			if (this.wall != null)
				this.prey = null;
		}

		if (this.prey != null && !Hulls.alive(this.prey))
			this.prey = null;

		Vec3 way = Vec3.ZERO;
		double speed = evolved() ? GROUND_EVOLVED : GROUND;

		if (this.wall != null) {
			if (this.tickCount % 5 == 0 && this.wall.world().distanceToSqr(center()) < 9 && climbOnPlaced())
				return;

			Vec3 aim = this.wall.world().add(this.wall.normal().scale(offset()));
			way = new Vec3(aim.x - getX(), 0, aim.z - getZ());
			double above = this.wall.world().y - getY();
			this.stuck = way.lengthSqr() < 2 || this.horizontalCollision ? this.stuck + 1 : Math.max(0, this.stuck - 1);

			if (this.tickCount % 10 == 0 && way.lengthSqr() < 36 && above > -2 && (above > 2 || this.stuck > 60) && above <= MAX_CLIMB && this.wall.usable()) {
				riseTo(this.wall);
				return;
			}

			if (way.lengthSqr() < 0.3)
				way = Vec3.ZERO;

			if (this.stuck > 200 || ++this.hunting > 1200) {
				shun(this.wall);
				this.wall = null;
			}
		}
		else if (this.prey != null) {
			AABB box = this.prey.getWorldBounds();

			if (this.tickCount % 5 == 0 && box.distanceToSqr(center()) < 9 && climbAboard())
				return;

			// Vers le bord du vaisseau, puis dessous, là où la coque est la plus basse.
			Vec3 aim = new Vec3(Math.clamp(getX(), box.minX, box.maxX), 0, Math.clamp(getZ(), box.minZ, box.maxZ));

			if (aim.subtract(getX(), 0, getZ()).lengthSqr() < 1)
				aim = box.getCenter();

			way = new Vec3(aim.x - getX(), 0, aim.z - getZ());
			this.stuck = way.lengthSqr() < 2 ? this.stuck + 1 : Math.max(0, this.stuck - 1);

			if (way.lengthSqr() < 0.3)
				way = Vec3.ZERO;

			// Trop haut pour grimper, ou bloqué : il s'envole une fois tout près.
			if (this.tickCount % 10 == 0 && way.lengthSqr() < 36 && (box.minY - getY() > 2 || this.stuck > 60) && takeOff(level))
				return;

			// Hors d'atteinte (coque cachée, place prise…) : il laisse tomber ce vaisseau une minute.
			if (this.stuck > 100 || ++this.hunting > 1200) {
				this.unreachable = this.prey.getUUID();
				this.giveUp = 1200;
				this.prey = null;
			}
		}
		else {
			if (--this.wander <= 0) {
				this.wander = 60 + this.random.nextInt(120);
				this.heading = this.random.nextInt(3) == 0 ? this.random.nextFloat() * Mth.TWO_PI : Float.NaN;
			}

			if (!Float.isNaN(this.heading)) {
				way = new Vec3(Math.cos(this.heading), 0, Math.sin(this.heading));
				speed *= 0.6;

				// Il évite les ravins et les chunks déjà pleins.
				BlockPos ahead = BlockPos.containing(position().add(way.scale(1.2)));
				boolean cliff = onGround() && level.noCollision(new AABB(ahead).expandTowards(0, -4, 0));
				boolean crowded = this.tickCount % 20 == 0 && !new ChunkPos(ahead.getX() >> 4, ahead.getZ() >> 4).equals(chunkPosition())
						&& countInChunk(level, ahead, kind()) >= MAX_PER_CHUNK;

				if (cliff || crowded)
					this.heading += Mth.PI;
			}
		}

		Vec3 wanted = way.lengthSqr() > 1e-4 ? way.normalize().scale(speed) : Vec3.ZERO;
		Vec3 motion = getDeltaMovement();
		double fall = isInWater() || isInLava() ? Math.min(motion.y + 0.03, 0.12) : (motion.y - 2 * Hulls.gravity(this)) * 0.98;

		// Contre un mur, il grimpe.
		if (this.horizontalCollision && wanted != Vec3.ZERO)
			fall = CLIMB;

		motion = new Vec3(Mth.lerp(0.3, motion.x, wanted.x), fall, Mth.lerp(0.3, motion.z, wanted.z));
		setDeltaMovement(motion);
		move(MoverType.SELF, motion);
		boolean moving = wanted != Vec3.ZERO;
		setState(moving ? CRAWLING : REST);

		if (moving) {
			setYRot(Mth.approachDegrees(getYRot(), (float)Math.toDegrees(Math.atan2(-wanted.x, wanted.z)), 16));
			this.yBodyRot = this.yHeadRot = getYRot();

			if (this.tickCount % 12 == 0)
				playSound(MobSounds.RAMPE, 0.35f, pitch());
		}

		setXRot(Mth.approachDegrees(getXRot(), moving && this.horizontalCollision ? -70 : 0, 12));
	}

	@Override
	public float maxUpStep() {
		return 1.1f;
	}

	/** Se hisse sur la coque si une face libre est à portée. */
	private boolean climbAboard() {
		Spot near = Hulls.around(new Hulls.Hull(level(), this.prey), this.prey.getTransform().toLocal(center()), 2, this::free);

		if (near == null || near.world().distanceToSqr(center()) > 2.2 * 2.2 || crowd(this.prey) >= MAX_PER_SHIP)
			return false;

		this.prey = null;
		attach(near);
		return true;
	}

	private boolean climbOnPlaced() {
		Spot near = Hulls.around(this.wall.hull(), center(), 2, this::free);

		if (near == null || near.world().distanceToSqr(center()) > 2.2 * 2.2 || crowd(near) >= MAX_PER_SHIP)
			return false;

		attach(near);
		return true;
	}

	private float pitch() {
		return (evolved() ? 0.75f : 1.1f) + this.random.nextFloat() * 0.15f;
	}

	private void loseTarget() {
		this.spot = null;
		this.hunting = 0;
	}

	// --- Sur la coque ---------------------------------------------------------------------------------

	private void hold(ServerLevel level) {
		if (this.pending != null && this.spot != null && this.spot.hull().alive()) {
			BlockState bitten = this.pending;
			this.pending = null;

			if (this.spot.state().getBlock() != bitten.getBlock() && swallow(level, bitten))
				return;
		}

		if (!keepHold(level))
			return;

		// Deux vaisseaux fusionnés peuvent en porter trop : les derniers venus lâchent prise.
		if ((this.tickCount + getId()) % 100 == 0
				&& Hulls.neighbours(this.spot, HullEater.class, other -> other.getId() < getId()).size() >= MAX_PER_SHIP) {
			detach();
			return;
		}

		if (this.tickCount % 20 == 0 && this.spot.ship() != null)
			Hulls.remember(this.spot.ship());

		if (evolved() && this.eaten >= HullFood.EVOLVE_AT && this.tickCount % 20 == 0)
			lay(level);

		if (isNoAi() || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
			setState(HOLD);
			return;
		}

		if (this.choosing) {
			this.choosing = false;
			this.path = Hulls.route(this.spot, this, HullFood::value);
			this.crawling = !this.path.isEmpty();
			this.stepTime = 0;
		}

		if (this.crawling) {
			crawlOnHull();
			return;
		}

		// Bloc protégé par un inhibiteur : il reste accroché sans mordre, et cherche de temps en temps à manger plus loin.
		if (Inhibitors.protects(level, this.spot.hull(), this.spot.block())) {
			setState(HOLD);
			this.clock = -CRAWL;
			this.choosing = (this.tickCount + getId()) % 100 == 0;
			return;
		}

		this.clock++;

		if (this.clock == 0)
			setState(BITE);
		else if (this.clock == BITE_HIT)
			bite(level);
		else if (this.clock == BITE_LENGTH)
			setState(HOLD);
		else if (this.clock >= BITE_PERIOD)
			this.clock = -1;
	}

	/** Avance d'un bloc sur le chemin ; place prise ou disparue : il en choisit un autre. */
	private void crawlOnHull() {
		setState(CRAWLING);

		if (++this.stepTime < (evolved() ? HULL_STEP_EVOLVED : HULL_STEP))
			return;

		this.stepTime = 0;
		Spot next = this.path.poll();

		if (next == null) {
			this.crawling = false;
			this.clock = -CRAWL;
			setState(HOLD);
			playSound(MobSounds.ACCROCHE, 0.6f, pitch());
		}
		else if (next.usable() && free(next)) {
			attach(next);
			playSound(MobSounds.RAMPE, 0.35f, pitch());
		}
		else {
			this.path.clear();
			this.crawling = false;
			this.choosing = true;
		}
	}

	private void bite(ServerLevel level) {
		BlockState food = this.spot.state();
		Vec3 at = this.spot.world().add(this.spot.normal().scale(0.1));
		Hulls.Bite bite = Hulls.bite(level, this.spot, evolved() ? EVOLVED_BITE : YOUNG_BITE);

		if (!bite.allowed()) {
			// Zone protégée ou réglage du serveur : il abandonne cette coque.
			if (++this.refused >= 3)
				detach();

			return;
		}

		this.refused = 0;
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, food), at.x, at.y, at.z, evolved() ? 14 : 7, 0.2, 0.2, 0.2, 0.05);
		level.playSound(null, at.x, at.y, at.z, MobSounds.MORD, SoundSource.HOSTILE, 0.8f, pitch());

		if (bite.later())
			this.pending = food;
		else if (bite.destroyed())
			swallow(level, food);
	}

	/** Compte un bloc avalé ; vrai s'il vient d'évoluer (cette instance est alors remplacée). */
	private boolean swallow(ServerLevel level, BlockState food) {
		this.eaten += HullFood.value(food);
		heal(evolved() ? 4 : 2);
		playSound(MobSounds.AVALE, 1f, pitch());

		if (evolved() || this.eaten < HullFood.EVOLVE_AT)
			return false;

		// Trop d'évolués ici : il réessaie au prochain bloc.
		if (countInChunk(level, blockPosition(), MobKind.MANGEUR_EVOLUE) >= MAX_PER_CHUNK)
			return false;

		evolve(level);
		return true;
	}

	/** Pond sur le vaisseau, ou au sol s'il en est proche ou trop endommagé. Sur le vaisseau : dedans à travers la coque ou dehors ; attend tant que tout est plein. */
	private void lay(ServerLevel level) {
		// Les pontes comptent d'avance : chacune trouvera une place libre à l'éclosion.
		if (Hulls.neighbours(this.spot, HullDweller.class, other -> true).size() >= MAX_PER_SHIP)
			return;

		Spot nest = Hulls.nest(this.spot.hull(), this.spot.local(), this.random, this::free);

		Hulls.Ground ground = nest == null || this.random.nextBoolean() ? Hulls.ground(level, this.spot, this.random, place -> HullEgg.clear(level, place)) : null;

		if (nest == null && ground == null)
			return;

		Vec3 there = ground != null ? HullEgg.center(ground) : nest.world();

		if (countInChunk(level, BlockPos.containing(there), MobKind.MANGEUR_OEUF) >= MAX_PER_CHUNK)
			return;

		HullEgg egg = new HullEgg(SpaceCraftMobs.TYPES.get(MobKind.MANGEUR_OEUF), level, MobKind.MANGEUR_OEUF);
		egg.snapTo(there);

		if (!level.addFreshEntity(egg))
			return;

		if (ground != null)
			egg.settle(ground);
		else
			egg.attach(nest);

		this.eaten -= HullFood.EVOLVE_AT;
		Vec3 at = center();
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 25, 0.3, 0.3, 0.3, 0.1);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, there.x, there.y, there.z, 25, 0.3, 0.3, 0.3, 0.1);
		level.playSound(null, there.x, there.y, there.z, MobSounds.POND, SoundSource.HOSTILE, 1.2f, 1f);
	}

	private void evolve(ServerLevel level) {
		HullEater next = new HullEater(SpaceCraftMobs.TYPES.get(MobKind.MANGEUR_EVOLUE), level, MobKind.MANGEUR_EVOLUE);
		next.snapTo(getX(), getY(), getZ(), getYRot(), getXRot());
		next.setCustomName(getCustomName());
		next.setCustomNameVisible(isCustomNameVisible());
		next.setHealth(next.getMaxHealth());

		if (!level.addFreshEntity(next))
			return;

		if (this.spot != null) {
			Spot start = this.spot.usable() ? this.spot : Hulls.around(this.spot.hull(), this.spot.local(), 3, next::free);

			if (start != null)
				next.attach(start);
		}

		Vec3 at = center();
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 60, 0.4, 0.4, 0.4, 0.15);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 30, 0.5, 0.5, 0.5, 0.2);
		level.playSound(null, at.x, at.y, at.z, MobSounds.EVOLUE, SoundSource.HOSTILE, 2f, 1f);
		discard();
	}

	@Override
	protected void onAttached() {
		this.pending = null;
		this.refused = 0;
		this.hunting = 0;
		this.rising = false;
		this.wall = null;
		this.clock = -CRAWL;

		if (this.crawling)
			setState(CRAWLING);
		else {
			this.choosing = true;
			setState(HOLD);

			if (this.tickCount > 1)
				playSound(MobSounds.ACCROCHE, 0.8f, pitch());
		}
	}

	@Override
	protected void onDetached() {
		this.pending = null;
		this.clock = 0;
		this.refused = 0;
		this.hunting = 0;
		this.crawling = false;
		this.rising = false;
		this.path.clear();
		setState(DRIFT);
	}

	private void setState(byte state) {
		if (state() != state)
			this.entityData.set(STATE, state);
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return holding() ? null : MobSounds.VOIX;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 160;
	}

	@Override
	public float getVoicePitch() {
		return pitch();
	}

	// --- Coups et mort --------------------------------------------------------------------------------

	@Override
	protected void tickDeath() {
		// Il lâche prise et part à la dérive, le temps de l'animation.
		if (!level().isClientSide())
			move(MoverType.SELF, getDeltaMovement());

		if (++this.deathTime >= DEATH_LENGTH && !level().isClientSide() && !isRemoved()) {
			level().broadcastEntityEvent(this, (byte)60);
			remove(RemovalReason.KILLED);
		}
	}

	@Override
	protected @Nullable SoundEvent getHurtSound(DamageSource source) {
		return MobSounds.BLESSE;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return MobSounds.MORT;
	}

	// --- Sauvegarde -----------------------------------------------------------------------------------

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("blocs_manges", this.eaten);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.eaten = input.getIntOr("blocs_manges", 0);

		if (holding())
			setState(HOLD);
	}

	// --- Animations -----------------------------------------------------------------------------------

	private static RawAnimation loop(String name) {
		return RawAnimation.begin().thenLoop("animation.mangeur_de_coque." + name);
	}

	private static final RawAnimation A_IDLE = loop("idle"), A_FLY = loop("fly"), A_CRAWL = loop("ramper"), A_REST = loop("repos_sol"), A_HOLD = loop("accroche"), A_BITE = loop("accroche_mord"),
			A_DEATH = RawAnimation.begin().thenPlayAndHold("animation.mangeur_de_coque.mort");

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<HullEater>("corps", 4, test -> {
			test.controller().setAnimationSpeed(state() == CRAWLING ? crawlSpeed() : 1);
			return test.setAndContinue(isDeadOrDying() ? A_DEATH : switch (state()) {
				case CRAWLING -> A_CRAWL;
				case REST -> A_REST;
				case HUNT -> A_FLY;
				case HOLD -> A_HOLD;
				case BITE -> A_BITE;
				default -> A_IDLE;
			});
		}));
	}

	/** L'ondulation avance de 1,5 bloc par seconde : on la cale sur la vitesse réelle pour qu'il ne patine pas. */
	private double crawlSpeed() {
		if (holding())
			return 20.0 / (evolved() ? HULL_STEP_EVOLVED : HULL_STEP) / 1.5;

		double moved = Math.sqrt((getX() - this.xo) * (getX() - this.xo) + (getZ() - this.zo) * (getZ() - this.zo));
		return Math.clamp(moved * 20 / 1.5, 0.5, 3.4);
	}
}
