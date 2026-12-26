package com.spacecraftmobs;

import com.spacecraftmobs.compat.Hulls;
import com.spacecraftmobs.compat.Hulls.Hull;
import com.spacecraftmobs.compat.Hulls.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Ce qui vit collé à une coque, vaisseau ou blocs posés dans le monde : mangeurs et pontes. Une seule créature par bloc. */
public abstract class HullDweller extends SpaceMob {
	private static final EntityDataAccessor<Boolean> HOLDING = SynchedEntityData.defineId(HullDweller.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> SHIP = SynchedEntityData.defineId(HullDweller.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<BlockPos> BLOCK = SynchedEntityData.defineId(HullDweller.class, EntityDataSerializers.BLOCK_POS);
	private static final EntityDataAccessor<Direction> FACE = SynchedEntityData.defineId(HullDweller.class, EntityDataSerializers.DIRECTION);

	/** Suivi de la coque côté client, posé par le code client (null sur un serveur dédié). */
	public static @Nullable ClientFollower clientFollower;
	/** Données d'affichage du client (position lissée sur la coque). */
	public @Nullable Object clientData;

	public interface ClientFollower {
		void tick(HullDweller mob);
	}

	/** Place tenue, ou visée en vol. */
	protected @Nullable Spot spot;
	/** Accroche relue d'une sauvegarde, en attendant que le vaisseau soit chargé. */
	private @Nullable UUID savedShip;
	private int waiting;
	/** Accroche relue d'une sauvegarde, sur un bloc du monde. */
	private boolean savedPlaced;

	/** {@link #shipId()} quand il tient un bloc du monde. */
	public static final int PLACED = -2;

	protected HullDweller(EntityType<? extends SpaceMob> type, Level level, MobKind kind) {
		super(type, level, kind);
	}

	/** Écart entre la coque et le centre de sa boîte. */
	public abstract double offset();

	/** Un tick de vie côté serveur, une fois le vaisseau retrouvé. */
	protected abstract void serverStep(ServerLevel level);

	/** Occupe-t-il un bloc pour lui seul ? Une flaque, non. */
	protected boolean solitary() {
		return true;
	}

	/** Tient-il aussi aux blocs de SpaceCraft posés dans le monde ? */
	protected boolean holdsPlaced() {
		return false;
	}

	/** Posé debout, la base contre le bloc (ponte, flaque), plutôt que la bouche contre la coque. */
	public boolean upright() {
		return false;
	}

	/** Posé sur un bloc du monde. */
	public boolean grounded() {
		return false;
	}

	/** Décalage du modèle le long de la normale, en blocs. */
	public float raise() {
		return 0;
	}

	/** Vient de s'accrocher à {@link #spot}. */
	protected void onAttached() {}

	/** Vient de lâcher la coque. */
	protected void onDetached() {}

	/** Écrit la place tenue sans vaisseau : ponte posée au sol. */
	protected void place(BlockPos block, Direction face) {
		this.entityData.set(BLOCK, block);
		this.entityData.set(FACE, face);
	}

	public boolean holding() {
		return this.entityData.get(HOLDING);
	}

	public @Nullable Spot spot() {
		return holding() ? this.spot : null;
	}

	public int shipId() {
		return this.entityData.get(SHIP);
	}

	public BlockPos heldBlock() {
		return this.entityData.get(BLOCK);
	}

	public Direction heldFace() {
		return this.entityData.get(FACE);
	}

	@Override
	protected boolean inert() {
		return false;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HOLDING, false);
		builder.define(SHIP, -1);
		builder.define(BLOCK, BlockPos.ZERO);
		builder.define(FACE, Direction.UP);
	}

	@Override
	public void tick() {
		super.tick();

		if (isRemoved())
			return;

		if (level() instanceof ServerLevel level) {
			if (!isAlive()) {
				if (holding())
					detach();
			}
			else if (this.savedShip != null)
				waitForShip(level);
			else if (this.savedPlaced) {
				this.savedPlaced = false;
				Spot saved = new Spot(new Hull(level, null), heldBlock(), heldFace());
				moveTo(saved.usable() && free(saved) ? saved : Hulls.aroundWorld(level, center(), 3, true, this::free));
			}
			else
				serverStep(level);
		}
		else if (clientFollower != null) {
			clientFollower.tick(this);
		}
	}

	private void waitForShip(ServerLevel level) {
		var ship = Hulls.ship(level, this.savedShip);
		setDeltaMovement(Vec3.ZERO);

		if (ship != null) {
			Spot saved = new Spot(ship, heldBlock(), heldFace());
			moveTo(saved.usable() && free(saved) ? saved : Hulls.around(saved.hull(), saved.local(), 3, this::free));
		}
		else if (++this.waiting > 200)
			detach();
	}

	/** Garde sa place sur la coque ; faux s'il a dû en changer ou lâcher. */
	protected boolean keepHold(ServerLevel level) {
		if (this.spot == null || !this.spot.hull().alive()) {
			// Vaisseau fusionné, coupé, rangé ou désassemblé : il se rattrape à ce qui reste.
			moveTo(Hulls.aroundWorld(level, center(), 3, holdsPlaced(), this::free));
			return false;
		}

		if (!this.spot.usable()) {
			Spot next = Hulls.around(this.spot.hull(), this.spot.local(), 3, this::free);
			moveTo(next != null ? next : Hulls.aroundWorld(level, center(), 3, holdsPlaced(), this::free));
			return false;
		}

		stick();
		return true;
	}

	/** Tient-il ou vise-t-il ce bloc ? Un bloc de plusieurs cases (cockpit, réacteur…) compte pour un seul. */
	private boolean takes(Spot wanted) {
		if (!solitary())
			return false;

		if (this.savedShip != null)
			return wanted.ship() != null && this.savedShip.equals(wanted.ship().getUUID()) && Hulls.sameBlock(wanted.hull(), heldBlock(), wanted.block());

		return this.spot != null && this.spot.hull().same(wanted.hull()) && (Hulls.sameBlock(wanted.hull(), this.spot.block(), wanted.block())
				|| this.spot.local().distanceToSqr(wanted.local()) < 0.8);
	}

	/** Un bloc chacun : ni deux corps sur le même bloc, ni deux corps l'un dans l'autre. */
	public boolean free(Spot wanted) {
		for (HullDweller other : level().getEntitiesOfClass(HullDweller.class, AABB.ofSize(wanted.world(), 14, 14, 14), HullDweller::isAlive)) {
			if (other != this && other.takes(wanted))
				return false;
		}

		// Un mangeur en approche est encore loin de la place qu'il vise.
		return !HullEater.reserved(level(), this, wanted);
	}

	/** Vise-t-il cette place depuis le large ? */
	boolean aimsAt(Spot wanted) {
		return !holding() && takes(wanted);
	}

	/** S'accroche à {@code target}. */
	public void attach(Spot target) {
		this.spot = target;
		this.savedShip = null;
		this.savedPlaced = false;
		this.waiting = 0;
		this.noPhysics = true;
		this.entityData.set(SHIP, target.ship() != null ? target.ship().getId() : PLACED);
		this.entityData.set(BLOCK, target.block());
		this.entityData.set(FACE, target.face());
		this.entityData.set(HOLDING, true);
		stick();
		onAttached();
	}

	protected void moveTo(@Nullable Spot next) {
		if (next != null)
			attach(next);
		else
			detach();
	}

	protected void detach() {
		if (this.spot != null && this.spot.hull().alive())
			setDeltaMovement(this.spot.velocity().add(this.spot.normal().scale(0.08)));

		this.spot = null;
		this.savedShip = null;
		this.savedPlaced = false;
		this.waiting = 0;
		this.noPhysics = false;
		this.entityData.set(SHIP, -1);
		this.entityData.set(HOLDING, false);
		onDetached();
	}

	/** Le vaisseau vient de changer de dimension : il l'y suit, à la même place. */
	public void followShip(ServerLevel level, Spot target) {
		Vec3 at = feet(target);

		if (teleport(new TeleportTransition(level, at, Vec3.ZERO, getYRot(), getXRot(), TeleportTransition.DO_NOTHING)) instanceof HullDweller arrived)
			arrived.attach(target);
	}

	private void stick() {
		Vec3 at = feet(this.spot);
		setDeltaMovement(Vec3.ZERO);
		setPos(at.x, at.y, at.z);
		this.fallDistance = 0;
	}

	private Vec3 feet(Spot target) {
		return target.world().add(target.normal().scale(offset())).subtract(0, getBbHeight() / 2, 0);
	}

	protected Vec3 center() {
		return getBoundingBox().getCenter();
	}

	@Override
	public void knockback(double power, double x, double z, @Nullable DamageSource source, float damage, boolean flag) {
		if (!holding())
			super.knockback(power, x, z, source, damage, flag);
	}

	/** Ni laisse, ni bateau : on ne l'emporte pas. */
	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	protected boolean canRide(Entity vehicle) {
		return false;
	}

	/** Mou : aucune chute ne le blesse. */
	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean isInWall() {
		return !holding() && super.isInWall();
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		UUID ship = this.savedShip != null ? this.savedShip : holding() && this.spot != null && this.spot.ship() != null ? this.spot.ship().getUUID() : null;
		boolean placed = this.savedPlaced || holding() && this.spot != null && this.spot.ship() == null;

		if (placed)
			output.putBoolean("sur_bloc_pose", true);

		if (ship != null)
			output.store("vaisseau", UUIDUtil.CODEC, ship);

		if (ship != null || placed) {
			output.store("bloc", BlockPos.CODEC, heldBlock());
			output.store("face", Direction.CODEC, heldFace());
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.savedShip = input.read("vaisseau", UUIDUtil.CODEC).orElse(null);

		this.savedPlaced = this.savedShip == null && input.getBooleanOr("sur_bloc_pose", false);

		if (this.savedShip != null || this.savedPlaced) {
			this.waiting = 0;
			this.noPhysics = true;
			this.entityData.set(BLOCK, input.read("bloc", BlockPos.CODEC).orElse(BlockPos.ZERO));
			this.entityData.set(FACE, input.read("face", Direction.CODEC).orElse(Direction.UP));
			this.entityData.set(HOLDING, true);
		}
	}
}
