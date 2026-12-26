package com.spacecraftmobs;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Morceau de la hitbox du {@link Maxi} : une boîte invisible qui suit son corps et lui transmet les coups. */
public class MaxiPart extends Entity {
	/** Place le long du corps (blocs devant le milieu) et taille de chaque boîte. */
	static final float[][] PLACES = {{58, 19}, {42, 20}, {25, 20}, {8, 20}, {-9, 20}, {-25, 18}, {-39, 14}, {-52, 10}};
	private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(MaxiPart.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Byte> PLACE = SynchedEntityData.defineId(MaxiPart.class, EntityDataSerializers.BYTE);

	public MaxiPart(EntityType<? extends MaxiPart> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(OWNER, -1);
		builder.define(PLACE, (byte)0);
	}

	void bind(Maxi owner, int place) {
		this.entityData.set(OWNER, owner.getId());
		this.entityData.set(PLACE, (byte)place);
		refreshDimensions();
		follow(owner);
	}

	public @Nullable Maxi owner() {
		return level().getEntity(this.entityData.get(OWNER)) instanceof Maxi maxi && !maxi.isRemoved() ? maxi : null;
	}

	/** Se place sur son anneau. */
	void follow(Maxi owner) {
		Vec3 at = owner.ring(PLACES[this.entityData.get(PLACE)][0]);
		setPos(at.x, at.y - getBbHeight() / 2, at.z);
	}

	@Override
	public void tick() {
		super.tick();
		Maxi owner = owner();

		if (owner != null)
			follow(owner);
		else if (!level().isClientSide())
			discard();
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		// Appelé pendant la construction, avant les données.
		float size = this.entityData == null ? 1 : PLACES[this.entityData.get(PLACE)][1];
		Maxi owner = this.entityData == null ? null : owner();
		return EntityDimensions.scalable(size, size).scale(owner == null ? 1 : owner.getScale() / owner.kind().scale());
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);

		if (PLACE.equals(accessor) || OWNER.equals(accessor))
			refreshDimensions();
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		Maxi owner = owner();
		return owner != null && owner.hurtServer(level, source, amount);
	}

	@Override
	public boolean is(Entity other) {
		return this == other || other == owner();
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
