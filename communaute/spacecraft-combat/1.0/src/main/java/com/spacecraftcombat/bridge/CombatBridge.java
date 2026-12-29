package com.spacecraftcombat.bridge;

import static java.lang.invoke.MethodType.methodType;

import com.spacecraft.combat.BulletSystem;
import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.WeaponService;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Passerelle vers le lancer de rayon balayé de SpaceCraft. Aucune logique de jeu ici. */
public final class CombatBridge {
	private static final Class<?> SWEEP = Internals.type("com.spacecraft.combat.BulletSystem$ShipSweep");
	private static final Class<?> IMPACT = Internals.type("com.spacecraft.combat.BulletSystem$Impact");
	private static final Class<?> IMPACT_KIND = Internals.type("com.spacecraft.combat.BulletSystem$Impact$Kind");
	private static final Class<?> INDEX = Internals.type("com.spacecraft.combat.EntityIndex");

	private static final MethodHandle SWEEPS = Internals.method(BulletSystem.class, "shipSweeps",
		methodType(List.class, ServerLevel.class, long.class), methodType(List.class, ServerLevel.class, long.class));
	private static final MethodHandle NEW_SWEEP = Internals.find(SWEEP, "<init>",
		methodType(Object.class, ShipEntity.class, ShipTransform.class, ShipTransform.class, AABB.class),
		lookup -> lookup.findConstructor(SWEEP, methodType(void.class, ShipEntity.class, ShipTransform.class, ShipTransform.class, AABB.class)));
	private static final MethodHandle SWEEP_SHIP = Internals.read(SWEEP, "ship", ShipEntity.class, ShipEntity.class);
	private static final MethodHandle SWEEP_CURRENT = Internals.read(SWEEP, "current", ShipTransform.class, ShipTransform.class);
	private static final MethodHandle SWEEP_BOUNDS = Internals.read(SWEEP, "bounds", AABB.class, AABB.class);
	private static final MethodHandle INDEX_BUILD = Internals.method(INDEX, "build", methodType(INDEX, ServerLevel.class),
		methodType(Object.class, ServerLevel.class));
	private static final MethodHandle TRACE = Internals.method(BulletSystem.class, "trace",
		methodType(IMPACT, ServerLevel.class, List.class, INDEX, Vec3.class, Vec3.class, Shooter.class, double.class),
		methodType(Object.class, ServerLevel.class, List.class, Object.class, Vec3.class, Vec3.class, Shooter.class, double.class));
	private static final MethodHandle KIND = Internals.read(IMPACT, "kind", IMPACT_KIND, Enum.class);
	private static final MethodHandle REMOVED = Internals.read(IMPACT, "removed", boolean.class, boolean.class);
	private static final MethodHandle POINT = Internals.read(IMPACT, "point", Vec3.class, Vec3.class);
	private static final MethodHandle POS = Internals.read(IMPACT, "pos", BlockPos.class, BlockPos.class);
	private static final MethodHandle STATE = Internals.read(IMPACT, "state", BlockState.class, BlockState.class);
	private static final MethodHandle SHIP = Internals.read(IMPACT, "ship", ShipEntity.class, ShipEntity.class);
	private static final MethodHandle ENTITY = Internals.read(IMPACT, "entity", Entity.class, Entity.class);
	private static final MethodHandle EFFECTS = Internals.method(BulletSystem.class, "impactEffects",
		methodType(void.class, ServerLevel.class, Vec3.class, BlockState.class, Vec3.class),
		methodType(void.class, ServerLevel.class, Vec3.class, BlockState.class, Vec3.class));
	private static final MethodHandle DISABLED = Internals.method(WeaponService.class, "notifyDisabled",
		methodType(void.class, ServerPlayer.class), methodType(void.class, ServerPlayer.class));
	/** Genres de contact de SpaceCraft, dans leur ordre. */
	private static final Kind[] KINDS = kinds();

	private CombatBridge() {
	}

	static void resolve() {
	}

	private static Kind[] kinds() {
		Object[] values = IMPACT_KIND.getEnumConstants();
		Kind[] kinds = new Kind[values.length];
		for (int i = 0; i < values.length; i++) {
			kinds[i] = Kind.valueOf(((Enum<?>) values[i]).name());
		}
		return kinds;
	}

	/** Vaisseaux et entités du niveau à ce tick, partagés par tous les tirs. */
	public static final class Scene {
		private final ServerLevel level;
		private final List<?> moving;
		private @Nullable List<?> still;
		private final Object entities;

		private Scene(ServerLevel level) {
			this.level = level;
			try {
				this.moving = (List) SWEEPS.invokeExact(level, level.getGameTime());
				this.entities = (Object) INDEX_BUILD.invokeExact(level);
			} catch (Throwable error) {
				throw Internals.rethrow(error);
			}
		}

		private List<?> still() throws Throwable {
			if (still == null) {
				List<Object> list = new ArrayList<>(moving.size());
				for (Object sweep : moving) {
					ShipTransform current = (ShipTransform) SWEEP_CURRENT.invokeExact(sweep);
					list.add((Object) NEW_SWEEP.invokeExact((ShipEntity) SWEEP_SHIP.invokeExact(sweep), current, current,
						(AABB) SWEEP_BOUNDS.invokeExact(sweep)));
				}
				still = list;
			}
			return still;
		}
	}

	public enum Kind {
		NONE, LOST, WORLD, SHIP, ENTITY
	}

	/** Premier contact d'un segment. */
	public record Hit(Kind kind, Vec3 point, @Nullable BlockPos pos, @Nullable BlockState state, @Nullable ShipEntity ship, @Nullable Entity entity) {
	}

	public static Scene scene(ServerLevel level) {
		return new Scene(level);
	}

	/**
	 * Premier contact de {@code from} à {@code to}. {@code still} : tir instantané, contre la pose actuelle des coques et non leur
	 * mouvement du tick.
	 */
	public static Hit trace(Scene scene, Vec3 from, Vec3 to, Shooter shooter, double limit, boolean still) {
		try {
			List<?> sweeps = still ? scene.still() : scene.moving;
			Object impact = (Object) TRACE.invokeExact(scene.level, (List) sweeps, scene.entities, from, to, shooter, limit);
			Kind kind = KINDS[((Enum<?>) (Enum) KIND.invokeExact(impact)).ordinal()];
			if (kind == Kind.NONE && (boolean) REMOVED.invokeExact(impact)) {
				kind = Kind.LOST;
			}
			return new Hit(kind, (Vec3) POINT.invokeExact(impact), (BlockPos) POS.invokeExact(impact), (BlockState) STATE.invokeExact(impact),
				(ShipEntity) SHIP.invokeExact(impact), (Entity) ENTITY.invokeExact(impact));
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}

	public static void impactEffects(ServerLevel level, Vec3 at, @Nullable BlockState state, Vec3 velocity) {
		try {
			EFFECTS.invokeExact(level, at, state, velocity);
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}

	public static void notifyDisabled(ServerPlayer player) {
		try {
			DISABLED.invokeExact(player);
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}
}
