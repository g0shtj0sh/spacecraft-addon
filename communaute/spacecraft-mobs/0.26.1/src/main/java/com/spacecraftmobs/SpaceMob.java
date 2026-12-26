package com.spacecraftmobs;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Créature sans gravité, immobile par défaut (voir {@link #inert()}) : sert seulement à être affichée. */
public class SpaceMob extends Mob implements GeoEntity {
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final MobKind kind;

	public SpaceMob(EntityType<? extends SpaceMob> type, Level level, MobKind kind) {
		super(type, level);
		this.kind = kind;
		this.noPhysics = true;
	}

	public MobKind kind() {
		return this.kind;
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor accessor, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
		SpawnGroupData result = super.finalizeSpawn(accessor, difficulty, reason, data);

		if (reason == EntitySpawnReason.SPAWN_ITEM_USE)
			placeInFrontOfPlayer(accessor.getLevel());

		return result;
	}

	/** Recule la créature pour la voir en entier, puis la tourne vers le joueur. */
	private void placeInFrontOfPlayer(ServerLevel level) {
		Player player = level.getNearestPlayer(this, 128);
		double x = getX(), y = getY() + this.kind.lift() * this.kind.scale(), z = getZ();

		if (player != null) {
			double yaw = Math.toRadians(player.getYRot());
			double dirX = -Math.sin(yaw), dirZ = Math.cos(yaw);

			for (float push = this.kind.distance(); push > 0; push -= 16) {
				if (level.hasChunkAt(BlockPos.containing(x + dirX * push, y, z + dirZ * push))) {
					x += dirX * push;
					z += dirZ * push;
					break;
				}
			}

			setYRot(player.getYRot() + 180f);
			this.yBodyRot = this.yBodyRotO = this.yHeadRot = this.yHeadRotO = this.yRotO = getYRot();
		}

		setPos(x, y, z);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		if (this.kind.animation() == null)
			return;

		RawAnimation loop = RawAnimation.begin().thenLoop(this.kind.animation());
		controllers.add(new AnimationController<SpaceMob>("boucle", 0, state -> state.setAndContinue(loop)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}

	/** Un coup en créatif ou /kill la retire ; rien d'autre ne la blesse. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!inert())
			return super.hurtServer(level, source, amount);

		if (!source.isCreativePlayer() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
			return false;

		discard();
		return true;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}

	// --- Limite par chunk -------------------------------------------------------------------------------

	/** Compte-t-elle dans la limite par chunk ? */
	protected boolean limited() {
		return true;
	}

	/** Au plus 15 créatures de chaque sorte par chunk (toute la hauteur). */
	public static final int MAX_PER_CHUNK = 15;
	/** Vrai seulement pour une créature qui vient d'apparaître, pas pour une créature relue d'une sauvegarde. */
	private boolean fresh = true;

	/** Créatures de cette sorte dans le chunk de {@code pos}, sans compter celle-ci. */
	public int countInChunk(ServerLevel level, BlockPos pos, MobKind kind) {
		int x = SectionPos.blockToSectionCoord(pos.getX()) << 4, z = SectionPos.blockToSectionCoord(pos.getZ()) << 4;
		AABB column = new AABB(x, level.getMinY() - 64, z, x + 16, level.getMaxY() + 64, z + 16);
		return level.getEntitiesOfClass(SpaceMob.class, column, mob -> mob != this && mob.kind == kind && mob.isAlive()
				&& SectionPos.blockToSectionCoord(mob.getBlockX()) << 4 == x && SectionPos.blockToSectionCoord(mob.getBlockZ()) << 4 == z).size();
	}

	@Override
	public void tick() {
		if (this.fresh && level() instanceof ServerLevel level) {
			this.fresh = false;

			if (limited() && countInChunk(level, blockPosition(), this.kind) >= MAX_PER_CHUNK) {
				if (level.getNearestPlayer(this, 128) instanceof Player player)
					player.sendOverlayMessage(Component.translatable("message.spacecraft_mobs.chunk_full", MAX_PER_CHUNK, getType().getDescription()));

				discard();
				return;
			}
		}

		super.tick();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("installe", true);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.fresh = !input.getBooleanOr("installe", false);
	}

	/** Créature sans vie propre, seulement affichée. */
	protected boolean inert() {
		return true;
	}

	// Fixé ici plutôt que dans les données de l'entité, que /summon remet à zéro.
	@Override
	public boolean isNoAi() {
		return inert() || super.isNoAi();
	}

	@Override
	public boolean isNoGravity() {
		return true;
	}

	@Override
	public void travel(Vec3 input) {}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void pushEntities() {}

	@Override
	protected void doPush(Entity entity) {}
}
