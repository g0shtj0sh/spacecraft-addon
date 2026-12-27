package fr.scaddons.resizer.client;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import fr.scaddons.resizer.Forme;
import fr.scaddons.resizer.Piece;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Repère d'une pièce posée quelque part : ses coordonnées (largeur x, hauteur y, longueur z, en cases) vers la grille, puis vers le monde. */
record Repere(Piece piece, BlockPos origine, ShipTransform pose) {
    static ShipTransform pose(ShipEntity v, float instant) {
        return v == null ? null : v.getClientExtension() instanceof ClientShipState s ? s.renderTransform(instant) : v.getTransform();
    }

    Vec3 grille(double x, double y, double z) {
        Vector3d q = piece.sens().rotation().transform(x - .5, y - .5, z - .5, new Vector3d());
        return new Vec3(q.x + .5 + origine.getX(), q.y + .5 + origine.getY(), q.z + .5 + origine.getZ());
    }

    Vec3 monde(double[] p) {
        Vec3 g = grille(p[0], p[1], p[2]);
        return pose == null ? g : pose.toWorld(g);
    }

    Vec3 direction(double[] d) {
        Vector3d q = piece.sens().rotation().transform(d[0], d[1], d[2], new Vector3d());
        Vec3 g = new Vec3(q.x, q.y, q.z);
        return pose == null ? g : pose.toWorldDir(g);
    }

    /** Faces de la pièce entière ; l'escalier est résumé par le plan de ses marches. */
    static List<double[][]> faces(Forme f, double l, double h, double w) {
        double[][] marches = {{0, h, 0}, {w, h, 0}, {w, 0, l}, {0, 0, l}};
        if (f == Forme.ESCALIER) return List.<double[][]>of(marches);
        double[] o = {0, 0, 0}, x = {w, 0, 0}, y = {0, h, 0}, z = {0, 0, l};
        if (f == Forme.COIN) return List.of(new double[][] {o, x, z}, new double[][] {o, y, x}, new double[][] {o, z, y}, new double[][] {x, y, z});
        return List.of(marches, new double[][] {o, x, {w, 0, l}, z}, new double[][] {o, y, {w, h, 0}, x}, new double[][] {o, z, y}, new double[][] {x, {w, h, 0}, {w, 0, l}});
    }
}
