package com.spacecraftmobs;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftmobs.compat.Hulls;
import com.spacecraftmobs.compat.Hulls.Ground;
import com.spacecraftmobs.compat.Hulls.Surface;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.DamageTypeTags;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Flaque de poison de 5 blocs de large, au sol, sur un astéroïde ou sur un vaisseau (elle le suit). Sans rien dessous, c'est un nuage de bulles.
 * Une dalle par bloc : elle ne dépasse pas dans le vide et suit une marche d'un bloc.
 */
public class ToxicPuddle extends HullDweller {
	public static final int LIFE = 10 * 20;
	/** Durée de l'animation de fin. */
	private static final int FADE = 16;
	private static final double RADIUS = 2.35;
	public static final int NONE = Integer.MIN_VALUE;
	/** Valeur des dalles pour un nuage. */
	public static final long CLOUD = 0;
	public static final String[] TILE_BONES = new String[25];
	private static final String A = "animation.flaque_toxique.";
	private static final RawAnimation A_POOL = RawAnimation.begin().thenPlay(A + "apparition").thenLoop(A + "boucle"),
			A_CLOUD = RawAnimation.begin().thenLoop(A + "nuage"), A_END = RawAnimation.begin().thenPlayAndHold(A + "fin");

	/** Deux bits par dalle : 0 rien, 1 à niveau, 2 un bloc plus bas, 3 un bloc plus haut. */
	private static final EntityDataAccessor<Long> TILES = SynchedEntityData.defineId(ToxicPuddle.class, EntityDataSerializers.LONG);
	private static final EntityDataAccessor<Boolean> GROUND = SynchedEntityData.defineId(ToxicPuddle.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> ENDING = SynchedEntityData.defineId(ToxicPuddle.class, EntityDataSerializers.BOOLEAN);
	/** Bloc plus bas que plein (dalle, tapis…) : la flaque descend d'autant. */
	private static final EntityDataAccessor<Float> DEPTH = SynchedEntityData.defineId(ToxicPuddle.class, EntityDataSerializers.FLOAT);

	static {
		for (int tile = 0; tile < 25; tile++)
			TILE_BONES[tile] = "dalle_" + tile / 5 + "_" + tile % 5;
	}

	private int age;
	private @Nullable LivingEntity thrower;

	public ToxicPuddle(EntityType<? extends SpaceMob> type, Level level) {
		super(type, level, MobKind.FLAQUE);
		this.blocksBuilding = false;
	}

	/** Répand une flaque sur {@code surface}, ou un nuage en {@code at} s'il n'y en a pas. */
	public static ToxicPuddle spill(ServerLevel level, @Nullable Surface surface, Vec3 at, @Nullable LivingEntity thrower) {
		ToxicPuddle puddle = new ToxicPuddle(Toxic.PUDDLE, level);
		puddle.thrower = thrower;
		puddle.snapTo(at.x, at.y - puddle.getBbHeight() / 2, at.z, 0, 0);

		if (surface != null) {
			Vec3 full = surface.spot() != null ? surface.spot().world() : Hulls.contact(surface.ground().block(), surface.ground().face());
			puddle.entityData.set(DEPTH, (float)Math.clamp(full.subtract(surface.point()).dot(surface.normal()), 0, 0.95));
		}

		if (surface != null && surface.ground() != null) {
			Ground ground = surface.ground();
			puddle.place(ground.block(), ground.face());
			puddle.entityData.set(GROUND, true);
			puddle.setPos(Hulls.contact(ground.block(), ground.face()).add(ground.face().getUnitVec3().scale(puddle.offset())).subtract(0, puddle.getBbHeight() / 2, 0));
		}
		else if (surface != null)
			puddle.attach(surface.spot());

		// Une flaque presque au même endroit est remplacée : deux images l'une dans l'autre scintilleraient.
		for (ToxicPuddle old : level.getEntitiesOfClass(ToxicPuddle.class, puddle.getBoundingBox().inflate(1)))
			old.discard();

		puddle.spread(level);
		level.addFreshEntity(puddle);
		return puddle;
	}

	// --- Dalles -----------------------------------------------------------------------------------------

	public long tiles() {
		return this.entityData.get(TILES);
	}

	/** Décalage d'une dalle en blocs, ou {@link #NONE}. */
	public static int step(long tiles, int tile) {
		return switch ((int)(tiles >> 2 * tile) & 3) {
			case 1 -> 0;
			case 2 -> -1;
			case 3 -> 1;
			default -> NONE;
		};
	}

	/** Direction dans le monde (ou le vaisseau) d'une direction de la flaque, dont le haut suit la face. */
	private static BlockPos turn(Direction face, int x, int y, int z) {
		Vector3f way = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), face.step()).transform(new Vector3f(x, y, z));
		return new BlockPos(Math.round(way.x), Math.round(way.y), Math.round(way.z));
	}

	/** Bloc sous la dalle ; l'axe X du modèle est inversé à l'affichage. */
	public static BlockPos under(BlockPos base, Direction face, int tile, int step) {
		return base.offset(turn(face, 2 - tile / 5, step, tile % 5 - 2));
	}

	private void spread(ServerLevel level) {
		long tiles = 0;

		if (holding() || grounded()) {
			ShipEntity ship = holding() && this.spot != null ? this.spot.ship() : null;

			for (int tile = 0; tile < 25; tile++) {
				if (Math.abs(tile / 5 - 2) == 2 && Math.abs(tile % 5 - 2) == 2)
					continue;

				for (int code = 1; code <= 3; code++) {
					int step = code == 1 ? 0 : code == 2 ? -1 : 1;

					if (Hulls.solid(level, ship, under(heldBlock(), heldFace(), tile, step)) && !Hulls.solid(level, ship, under(heldBlock(), heldFace(), tile, step + 1))) {
						tiles |= (long)code << 2 * tile;
						break;
					}
				}
			}
		}

		this.entityData.set(TILES, tiles);
	}

	// --- Vie --------------------------------------------------------------------------------------------

	@Override
	protected void serverStep(ServerLevel level) {
		if (holding())
			keepHold(level);
		else if (grounded() && this.age % 10 == 0 && !Hulls.solid(level, null, heldBlock()))
			this.entityData.set(GROUND, false);

		if (this.age % 10 == 0)
			spread(level);

		if (++this.age >= LIFE) {
			discard();
			return;
		}

		if (this.age == LIFE - FADE)
			this.entityData.set(ENDING, true);

		if (this.age % 40 == 8 && this.age < LIFE - FADE)
			playSound(MobSounds.GRESILLE, 0.7f, 0.9f + this.random.nextFloat() * 0.2f);

		if (this.age % 5 == 0 && this.age < LIFE - FADE) {
			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center(), 8, 8, 8), Toxic::harms)) {
				if (touches(victim))
					Toxic.poison(victim, 80, 0, this.thrower);
			}
		}
	}

	/** A-t-il les pieds dedans (ou n'importe quelle partie du corps, dans un nuage) ? */
	public boolean touches(LivingEntity victim) {
		long tiles = tiles();

		if (tiles == CLOUD)
			return victim.getBoundingBox().distanceToSqr(center()) < 2 * 2;

		Vec3 feet = victim.position();
		// Sur un mur ou un plafond, c'est le milieu du corps qui compte.
		boolean floor = this.spot != null ? this.spot.normal().y > 0.7 : heldFace() == Direction.UP;
		double margin = floor ? 0.5 : 1.3;

		if (!floor)
			feet = victim.getBoundingBox().getCenter();

		Vec3 local = holding() && this.spot != null ? this.spot.ship().getTransform().toLocal(feet) : feet;
		Vector3f in = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), heldFace().step()).conjugate()
				.transform(local.subtract(Hulls.contact(heldBlock(), heldFace())).toVector3f());

		if (Math.hypot(in.x, in.z) > RADIUS)
			return false;

		int step = step(tiles, Math.clamp(2 - Math.round(in.x), 0, 4) * 5 + Math.clamp(Math.round(in.z) + 2, 0, 4));
		double height = in.y - step + this.entityData.get(DEPTH);
		return step != NONE && height > -0.6 && height < margin;
	}

	@Override
	public void tick() {
		super.tick();

		if (!level().isClientSide() || this.entityData.get(ENDING) || this.tickCount < 10 || this.random.nextInt(3) != 0)
			return;

		long tiles = tiles();
		Vec3 at = center();

		if (tiles == CLOUD) {
			level().addParticle(Toxic.BUBBLE, at.x + this.random.nextGaussian() * 0.8, at.y + this.random.nextGaussian() * 0.8, at.z + this.random.nextGaussian() * 0.8, 0, 0, 0);
			return;
		}

		int tile = this.random.nextInt(25), step = step(tiles, tile);

		// Sur une coque en mouvement, les bulles resteraient en arrière.
		if (step != NONE && grounded()) {
			Vec3 out = heldFace().getUnitVec3();
			Vec3 spot = Vec3.atCenterOf(under(heldBlock(), heldFace(), tile, step)).add(out.scale(0.56 - this.entityData.get(DEPTH)))
					.add(new Vec3(this.random.nextDouble() - 0.5, this.random.nextDouble() - 0.5, this.random.nextDouble() - 0.5).multiply(1 - Math.abs(out.x), 1 - Math.abs(out.y), 1 - Math.abs(out.z)));

			if (spot.distanceTo(Hulls.contact(heldBlock(), heldFace())) < 2)
				level().addParticle(Toxic.BUBBLE, spot.x, spot.y, spot.z, out.x * 0.04, out.y * 0.04, out.z * 0.04);
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(TILES, CLOUD);
		builder.define(GROUND, false);
		builder.define(ENDING, false);
		builder.define(DEPTH, 0f);
	}

	@Override
	public double offset() {
		return 0.25;
	}

	@Override
	protected boolean solitary() {
		return false;
	}

	@Override
	protected boolean limited() {
		return false;
	}

	@Override
	public boolean upright() {
		return true;
	}

	@Override
	public boolean grounded() {
		return this.entityData.get(GROUND);
	}

	/** Un rien de décalage entre flaques voisines, pour qu'elles ne scintillent pas en se chevauchant. */
	@Override
	public float raise() {
		return (getId() & 3) * 0.012f - this.entityData.get(DEPTH);
	}

	// Du liquide : on ne peut ni la viser, ni la frapper, ni la bousculer.
	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	public boolean canBeSeenAsEnemy() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
			discard();

		return false;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<ToxicPuddle>("nappe", 0, test -> test.setAndContinue(this.entityData.get(ENDING) ? A_END : tiles() == CLOUD ? A_CLOUD : A_POOL)));
	}
}
