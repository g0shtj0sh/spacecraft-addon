package com.spacecraftcombat.bridge;

import static java.lang.invoke.MethodType.methodType;

import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import com.spacecraft.shield.ShipShield;
import com.spacecraft.ship.ShipEntity;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import org.jspecify.annotations.Nullable;

/** Passerelle vers le bouclier de SpaceCraft : lui seul modifie sa charge, ses délais et sa rupture. */
public final class ShieldBridge {
	private static final double NOTHING = 0.01;
	private static final MethodType ABSORBED = methodType(double.class, ShipEntity.class, double.class, double.class, double.class, double.class,
		double.class);

	private static final MethodHandle ROOT = Internals.method(ShipShield.class, "root", methodType(ShipEntity.class, ShipEntity.class),
		methodType(ShipEntity.class, ShipEntity.class));
	private static final MethodHandle ACTIVE = Internals.method(ShieldGeneratorBlockEntity.class, "of",
		methodType(ShieldGeneratorBlockEntity.class, ShipEntity.class), methodType(ShieldGeneratorBlockEntity.class, ShipEntity.class));
	private static final MethodHandle ABSORB = Internals.find(ShieldGeneratorBlockEntity.class, "absorb",
		ABSORBED.insertParameterTypes(0, ShieldGeneratorBlockEntity.class),
		lookup -> lookup.findVirtual(ShieldGeneratorBlockEntity.class, "absorb", ABSORBED));
	private static final MethodHandle LEADER = Internals.find(ShipShield.class, "leader",
		methodType(ShieldGeneratorBlockEntity.class, ShipShield.class),
		lookup -> lookup.findGetter(ShipShield.class, "leader", ShieldGeneratorBlockEntity.class));
	private static final MethodHandle PAUSE = Internals.find(ShipShield.class, "pauseUntil", methodType(long.class, ShipShield.class),
		lookup -> lookup.findGetter(ShipShield.class, "pauseUntil", long.class));
	private static final MethodHandle SET_PAUSE = Internals.find(ShipShield.class, "pauseUntil", methodType(void.class, ShipShield.class, long.class),
		lookup -> lookup.findSetter(ShipShield.class, "pauseUntil", long.class));

	private ShieldBridge() {
	}

	static void resolve() {
	}

	/** Racine du domaine protégé : le vaisseau et ses parties articulées, jamais un vaisseau seulement amarré. */
	public static ShipEntity root(ShipEntity ship) {
		try {
			return (ShipEntity) ROOT.invokeExact(ship);
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}

	/** Générateur dont le champ protège ce vaisseau à cet instant, ou null. */
	public static @Nullable ShieldGeneratorBlockEntity active(ShipEntity ship) {
		try {
			return (ShieldGeneratorBlockEntity) ACTIVE.invokeExact(ship);
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}

	/** Générateur qui mène le domaine, champ levé ou non. */
	public static @Nullable ShieldGeneratorBlockEntity leader(ShipEntity ship) {
		ShipShield place = root(ship).shield();
		try {
			return (ShieldGeneratorBlockEntity) LEADER.invokeExact(place);
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}

	/** Une absorption native, avec le coefficient final du type. Rend les dégâts bruts restants. */
	public static double absorb(ShipEntity ship, double damage, double multiplier, double x, double y, double z) {
		ShieldGeneratorBlockEntity shield = multiplier > 0 ? active(ship) : null;
		if (shield == null) {
			return damage;
		}
		try {
			double left = (double) ABSORB.invokeExact(shield, ship, damage, multiplier, x, y, z);
			return left <= NOTHING ? 0 : left;
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}

	private static long pauseUntil(ShipShield place) {
		try {
			return (long) PAUSE.invokeExact(place);
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}

	/** Ticks avant la prochaine recharge permise du domaine. */
	public static long pause(ShipEntity ship, long now) {
		ShieldGeneratorBlockEntity leader = leader(ship);
		return Math.max(pauseUntil(root(ship).shield()) - now, leader == null ? 0 : leader.pauseTicks());
	}

	/** Repousse la recharge jusqu'à cette échéance, sans jamais raccourcir un délai plus long. */
	public static void delay(ShipEntity ship, long until) {
		ShipShield place = root(ship).shield();
		long later = Math.max(pauseUntil(place), until);
		try {
			SET_PAUSE.invokeExact(place, later);
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
	}
}
