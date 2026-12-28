package fr.scaddons.creatif.baton;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.physics.RigidBodyState;
import com.spacecraft.ship.physics.ShipForceProvider;
import org.joml.Vector3d;

/**
 * Source de force du bâton. Appelée à chaque sous-pas pour chaque vaisseau simulé : elle sort tout de suite si celui-ci n'est pas porté.
 * Inscrite après toutes les autres (démarrage du serveur) : force et couple reçus contiennent déjà la gravité et les propulseurs.
 */
final class ForceBaton implements ShipForceProvider {
    @Override
    public void accumulate(ShipEntity ship, RigidBodyState state, Vector3d force, Vector3d torque, double dt) {
        Transport t = Baton.parCorps(ship);
        if (t == null) return;
        Calcul.force(state.velocity, t.vitesse, t.masse, dt, force, t.tmp);
        Calcul.couple(state.angularVelocity, t.rotation, t.inertie, state.rotation, t.alphaMax, dt, torque, t.tmp);
    }

    @Override
    public boolean keepsAwake(ShipEntity ship) {
        return Baton.parCorps(ship) != null;
    }

    @Override
    public double maxLinearAcceleration(ShipEntity ship) {
        return Baton.parCorps(ship) == null ? 0.0 : Calcul.ACCELERATION;
    }

    @Override
    public double maxAngularAcceleration(ShipEntity ship) {
        Transport t = Baton.parCorps(ship);
        return t == null ? 0.0 : t.alphaMax;
    }
}
