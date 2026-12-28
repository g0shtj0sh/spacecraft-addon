package fr.spacetractor;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.physics.RigidBodyState;
import com.spacecraft.ship.physics.ShipForceProvider;
import java.util.Map;
import java.util.WeakHashMap;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/** Les forces des rayons sur les vaisseaux, calculées une fois par tick par chaque bloc et données au moteur physique de SpaceCraft. */
final class TractorForces implements ShipForceProvider {
	private static final Map<ShipEntity, Pull> PULLS = new WeakHashMap<>();

	/** La somme des rayons au tick {@link #tick}. */
	private static final class Pull {
		long tick = Long.MIN_VALUE;
		final Vector3d force = new Vector3d(), torque = new Vector3d();
	}

	static void add(ShipEntity ship, Vector3dc force, Vector3dc torque, long now) {
		Pull pull = PULLS.computeIfAbsent(ship, key -> new Pull());
		if (pull.tick != now) {
			pull.force.zero();
			pull.torque.zero();
			pull.tick = now;
		}
		pull.force.add(force);
		pull.torque.add(torque);
	}

	static void clear() {
		PULLS.clear();
	}

	private static @Nullable Pull current(ShipEntity ship) {
		if (PULLS.isEmpty() || ship.level().isClientSide()) {
			return null;
		}
		Pull pull = PULLS.get(ship);
		return pull != null && ship.level().getGameTime() - pull.tick <= 1 ? pull : null;
	}

	@Override
	public void accumulate(ShipEntity ship, RigidBodyState state, Vector3d force, Vector3d torque, double dt) {
		Pull pull = current(ship);
		if (pull != null) {
			force.add(pull.force);
			torque.add(pull.torque);
		}
	}

	@Override
	public boolean keepsAwake(ShipEntity ship) {
		Pull pull = current(ship);
		return pull != null && pull.force.length() > ship.getMass() * 0.02;
	}

	@Override
	public double maxLinearAcceleration(ShipEntity ship) {
		Pull pull = current(ship);
		return pull == null || ship.getMass() <= 0 ? 0.0 : pull.force.length() / ship.getMass();
	}
}
