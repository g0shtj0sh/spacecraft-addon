package com.spacecraftcombat.bridge;

import static java.lang.invoke.MethodType.methodType;

import com.spacecraft.content.blockentity.ship.GyroscopeBlockEntity;
import com.spacecraft.ship.control.ShipControlState;
import com.spacecraftcombat.module.ModuleState;
import java.lang.invoke.MethodHandle;
import java.util.List;

/** Lecture des gyroscopes relevés par le contrôleur de vol de SpaceCraft. */
public final class ControlBridge {
	private static final MethodHandle GYROSCOPES = Internals.find(ShipControlState.class, "gyroscopes", methodType(List.class, ShipControlState.class),
		lookup -> lookup.findGetter(ShipControlState.class, "gyroscopes", List.class));

	private ControlBridge() {
	}

	static void resolve() {
	}

	/** Efficacité moyenne des gyroscopes en marche, 1 sans gyroscope. */
	public static double gyroscopeEfficiency(ShipControlState control) {
		List<?> gyroscopes;
		try {
			gyroscopes = (List<?>) (List) GYROSCOPES.invokeExact(control);
		} catch (Throwable error) {
			throw Internals.rethrow(error);
		}
		double sum = 0;
		int count = 0;
		for (Object one : gyroscopes) {
			GyroscopeBlockEntity gyroscope = (GyroscopeBlockEntity) one;
			if (gyroscope.isWorking()) {
				sum += ModuleState.efficiency(gyroscope);
				count++;
			}
		}
		return count == 0 ? 1 : sum / count;
	}
}
