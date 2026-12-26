package com.spacecraftmobs;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Poison du Pallastre : crachat, bombe, flaque et particules. */
public final class Toxic {
	public static final EntityType<ToxicGlob> SPIT = glob("crachat_toxique", 0.5f, false), BOMB = glob("bombe_toxique", 0.75f, true);
	public static final EntityType<SpaceMob> PUDDLE = register(MobKind.FLAQUE.id(), EntityType.Builder.<SpaceMob>of(ToxicPuddle::new, MobCategory.MISC)
			.sized(MobKind.FLAQUE.width(), MobKind.FLAQUE.height()).noLootTable().noSave().fireImmune().clientTrackingRange(8).updateInterval(20));
	public static final SimpleParticleType DROP = particle("goutte_toxique"), BUBBLE = particle("bulle_toxique");

	private Toxic() {}

	private static EntityType<ToxicGlob> glob(String name, float size, boolean bomb) {
		return register(name, EntityType.Builder.<ToxicGlob>of((type, level) -> new ToxicGlob(type, level, bomb), MobCategory.MISC)
				.sized(size, size).noLootTable().noSave().clientTrackingRange(8).updateInterval(2));
	}

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, SpaceCraftMobs.id(name), builder.build(ResourceKey.create(Registries.ENTITY_TYPE, SpaceCraftMobs.id(name))));
	}

	private static SimpleParticleType particle(String name) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, SpaceCraftMobs.id(name), FabricParticleTypes.simple());
	}

	static void initialize() {
		FabricDefaultAttributeRegistry.register(PUDDLE, Mob.createMobAttributes());
	}

	/** Les Pallastres et leurs flaques ne craignent pas leur propre poison. */
	public static boolean harms(Entity entity) {
		return entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator() && !(entity instanceof Pallastre) && !(entity instanceof ToxicPuddle);
	}

	/** Empoisonne, sans relancer un poison encore frais : le relancer à chaque instant ferait bien plus de dégâts que prévu. */
	public static void poison(LivingEntity victim, int ticks, int amplifier, @Nullable Entity source) {
		MobEffectInstance current = victim.getEffect(MobEffects.POISON);

		if (current == null || current.getAmplifier() < amplifier || current.getAmplifier() == amplifier && current.getDuration() < ticks / 2)
			victim.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, amplifier), source);
	}

	static void burst(ServerLevel level, Vec3 at, int count, double spread, double speed) {
		level.sendParticles(DROP, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}
}
