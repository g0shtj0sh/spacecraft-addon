package com.spacecraftmobs;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.spacecraftmobs.compat.Hulls;
import com.spacecraftmobs.compat.Hulls.Ground;
import com.spacecraftmobs.compat.Hulls.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Ponte d'un mangeur évolué, collée à un bloc du vaisseau ou posée au sol. Donne un jeune au bout de 10 minutes si personne ne la détruit. */
public class HullEgg extends HullDweller {
	public static final int HATCH_TIME = 10 * 60 * 20;
	/** Elle tremble pendant les 30 dernières secondes. */
	private static final int SHAKE_TIME = 30 * 20;
	private static final EntityDataAccessor<Boolean> SHAKING = SynchedEntityData.defineId(HullEgg.class, EntityDataSerializers.BOOLEAN);
	private static final RawAnimation A_IDLE = RawAnimation.begin().thenLoop("animation.mangeur_de_coque_oeuf.idle"),
			A_HATCH = RawAnimation.begin().thenLoop("animation.mangeur_de_coque_oeuf.eclosion");

	private static final EntityDataAccessor<Boolean> GROUND = SynchedEntityData.defineId(HullEgg.class, EntityDataSerializers.BOOLEAN);
	private static final double OFFSET = 0.35;

	private int age;

	public HullEgg(EntityType<? extends SpaceMob> type, Level level, MobKind kind) {
		super(type, level, kind);
		this.noPhysics = false;
	}

	public int age() {
		return this.age;
	}

	@Override
	public double offset() {
		return OFFSET;
	}

	// --- Au sol -----------------------------------------------------------------------------------------

	@Override
	public boolean grounded() {
		return this.entityData.get(GROUND);
	}

	@Override
	protected boolean holdsPlaced() {
		return true;
	}

	@Override
	public boolean upright() {
		return true;
	}

	/** Centre d'une ponte posée là. */
	public static Vec3 center(Ground ground) {
		return Hulls.contact(ground.block(), ground.face()).add(ground.face().getUnitVec3().scale(OFFSET));
	}

	/** Aucune autre ponte ni mangeur à cet endroit ? */
	public static boolean clear(ServerLevel level, Ground ground) {
		return level.getEntitiesOfClass(HullDweller.class, AABB.ofSize(center(ground), 0.8, 0.8, 0.8), HullDweller::isAlive).isEmpty();
	}

	/** Se pose au sol. */
	public void settle(Ground ground) {
		place(ground.block(), ground.face());
		this.entityData.set(GROUND, true);
		this.noPhysics = true;
		setDeltaMovement(Vec3.ZERO);
		setPos(center(ground).subtract(0, getBbHeight() / 2, 0));
	}

	/** Sans coque ni sol : elle tombe s'il y a de la gravité, sinon elle dérive. */
	private void loose(ServerLevel level) {
		if (grounded()) {
			setDeltaMovement(Vec3.ZERO);

			if (this.tickCount % 10 != 0 || Hulls.holds(level, new Ground(heldBlock(), heldFace())))
				return;

			this.entityData.set(GROUND, false);
			this.noPhysics = false;
		}

		setDeltaMovement(getDeltaMovement().scale(0.97).add(0, -Hulls.gravity(this), 0));
		move(MoverType.SELF, getDeltaMovement());

		if (onGround()) {
			Ground under = new Ground(BlockPos.containing(getX(), getY() - 0.1, getZ()), Direction.UP);

			if (Hulls.holds(level, under) && level.getEntitiesOfClass(HullEgg.class, AABB.ofSize(center(under), 0.5, 0.5, 0.5), other -> other != this && other.grounded()).isEmpty())
				settle(under);
			else
				setDeltaMovement(getDeltaMovement().multiply(0.6, 0, 0.6));
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(SHAKING, false);
		builder.define(GROUND, false);
	}

	@Override
	protected void serverStep(ServerLevel level) {
		if (holding())
			keepHold(level);
		else
			loose(level);

		if (isNoAi())
			return;

		this.age++;
		boolean shaking = this.age >= HATCH_TIME - SHAKE_TIME;

		if (this.entityData.get(SHAKING) != shaking)
			this.entityData.set(SHAKING, shaking);

		// Vaisseau ou chunk plein : elle attend qu'une place se libère.
		if (this.age >= HATCH_TIME && this.age % 20 == 0)
			hatch(level);
	}

	private void hatch(ServerLevel level) {
		Spot spot = spot();

		if (countInChunk(level, blockPosition(), MobKind.MANGEUR_JEUNE) >= MAX_PER_CHUNK || spot != null && HullEater.full(spot))
			return;

		HullEater young = new HullEater(SpaceCraftMobs.TYPES.get(MobKind.MANGEUR_JEUNE), level, MobKind.MANGEUR_JEUNE);
		young.snapTo(getX(), getY(), getZ(), getYRot(), 0);

		if (!level.addFreshEntity(young))
			return;

		Vec3 at = center();
		discard();

		if (spot != null)
			young.attach(spot);

		level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 20, 0.3, 0.3, 0.3, 0.1);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 15, 0.3, 0.3, 0.3, 0.15);
		level.playSound(null, at.x, at.y, at.z, MobSounds.OEUF_ECLOT, SoundSource.HOSTILE, 1.2f, 1f);
	}

	/** Mains nues ou objet quelconque : sans effet, il faut une arme ou un outil. En créatif, tout marche. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getDirectEntity() instanceof Player player && !player.isCreative()) {
			ItemStack held = player.getMainHandItem();

			if (!held.has(DataComponents.WEAPON) && !held.has(DataComponents.TOOL)) {
				playSound(MobSounds.OEUF_FRAPPE, 0.4f, 1.5f);
				return false;
			}
		}

		return super.hurtServer(level, source, amount);
	}

	/** Le clic molette ne donne pas d'œuf. */
	@Override
	public ItemStack getPickResult() {
		return ItemStack.EMPTY;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return MobSounds.OEUF_COEUR;
	}

	@Override
	public int getAmbientSoundInterval() {
		return this.entityData.get(SHAKING) ? 15 : 160;
	}

	@Override
	protected @Nullable SoundEvent getHurtSound(DamageSource source) {
		return MobSounds.OEUF_FRAPPE;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return MobSounds.OEUF_CREVE;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("age_ponte", this.age);

		if (grounded()) {
			output.putBoolean("au_sol", true);
			output.store("bloc", BlockPos.CODEC, heldBlock());
			output.store("face", Direction.CODEC, heldFace());
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.age = input.getIntOr("age_ponte", 0);
		boolean grounded = input.getBooleanOr("au_sol", false);
		this.entityData.set(GROUND, grounded);

		if (grounded) {
			this.noPhysics = true;
			place(input.read("bloc", BlockPos.CODEC).orElse(BlockPos.ZERO), input.read("face", Direction.CODEC).orElse(Direction.UP));
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<HullEgg>("corps", 4, test -> test.setAndContinue(this.entityData.get(SHAKING) ? A_HATCH : A_IDLE)));
	}
}
