package fr.scaddons.creatif.baton;

import com.spacecraft.remote.camera.WorldClip;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Place libre devant un vaisseau lancé. Les points de départ (surface avant de la coque, au plus {@value #COTE} × {@value #COTE}) sont
 * cherchés une fois, au lancer : la coque ne tourne pas pendant sa course. Un relevé ne lit ensuite que le monde et les vaisseaux du couloir.
 * Une zone non chargée compte comme un mur, et n'est jamais chargée par le relevé.
 */
final class Sonde {
    static final int COTE = 8;

    private final Vec3 sens;
    /** Points de la face avant, depuis la position du vaisseau. */
    private final List<Vec3> departs = new ArrayList<>();

    Sonde(ShipEntity ship, List<ShipEntity> membres, Vec3 sens) {
        this.sens = sens;
        Vec3 u = sens.cross(Math.abs(sens.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize(), v = sens.cross(u);
        AABB boite = boite(membres);
        Vec3 o = boite.getCenter();
        double du = 0, dv = 0, ds = 0;
        for (int i = 0; i < 8; i++) {
            Vec3 c = new Vec3((i & 1) == 0 ? boite.minX : boite.maxX, (i & 2) == 0 ? boite.minY : boite.maxY, (i & 4) == 0 ? boite.minZ : boite.maxZ).subtract(o);
            du = Math.max(du, Math.abs(c.dot(u)));
            dv = Math.max(dv, Math.abs(c.dot(v)));
            ds = Math.max(ds, Math.abs(c.dot(sens)));
        }
        int nu = Math.clamp((int) Math.ceil(2 * du), 1, COTE), nv = Math.clamp((int) Math.ceil(2 * dv), 1, COTE);
        Vec3 fond = sens.scale(ds + 1.0);
        for (int i = 0; i < nu; i++) {
            for (int j = 0; j < nv; j++) {
                Vec3 p = o.add(u.scale(du * ((2 * i + 1.0) / nu - 1.0))).add(v.scale(dv * ((2 * j + 1.0) / nv - 1.0)));
                ShipRaycast.Hit avant = null;
                for (ShipEntity m : membres) {
                    ShipRaycast.Hit h = ShipRaycast.clip(m, p.add(fond), p.subtract(fond));
                    if (h != null && (avant == null || h.distance() < avant.distance())) avant = h;
                }
                if (avant != null) departs.add(avant.location().subtract(ship.position()));
            }
        }
    }

    /** Distance libre devant la coque, {@code max} au plus. */
    double libre(ShipEntity ship, List<ShipEntity> membres, double max) {
        ServerLevel level = (ServerLevel) ship.level();
        List<ShipEntity> autres = new ArrayList<>(ShipManager.get(level).intersecting(boite(membres).expandTowards(sens.scale(max))));
        autres.removeAll(membres);
        double libre = max;
        for (Vec3 d : departs) {
            Vec3 de = ship.position().add(d);
            WorldClip.Result r = WorldClip.clip(level, de, de.add(sens.scale(libre)), false, null);
            if (r.stop() != WorldClip.Stop.CLEAR) libre = Math.min(libre, r.distance());
            for (ShipEntity s : autres) {
                if (libre < 0.01) return 0.0;
                ShipRaycast.Hit h = ShipRaycast.clip(s, de, de.add(sens.scale(libre)));
                if (h != null) libre = Math.min(libre, h.distance());
            }
            if (libre < 0.01) return 0.0;
        }
        return libre;
    }

    private static AABB boite(List<ShipEntity> membres) {
        AABB b = membres.getFirst().getWorldBounds();
        for (ShipEntity m : membres) b = b.minmax(m.getWorldBounds());
        return b;
    }
}
