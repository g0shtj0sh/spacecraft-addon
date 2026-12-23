package fr.scaddons.camera;

import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.client.ship.ClientAttachment;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.client.suit.FreeOrientation;
import com.spacecraft.seat.WorldSeatEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.ship.attach.ShipAttachment;
import com.spacecraft.ship.math.ShipTransform;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/** Tout ce qui touche SpaceCraft : lecture seule, et la même rotation que celle de la souris. Chargée seulement s'il est installé. */
final class AvecSpaceCraft {
    private static final Vector3d CENTRE = new Vector3d();

    private AvecSpaceCraft() {
    }

    static KeyMapping.Category categorie() {
        return ModKeyMappings.CATEGORY;
    }

    /** SpaceCraft a déjà une touche « tourner la caméra », qui zoome avec la molette : la vue libre prend la même. */
    static KeyMapping toucheZoom() {
        return ModKeyMappings.CAMERA_ORBIT;
    }

    static boolean descendre() {
        return ModKeyMappings.SHIP_DOWN.isDown();
    }

    static boolean siegeFixe(Entity vehicule) {
        return vehicule instanceof WorldSeatEntity || vehicule instanceof ShipEntity;
    }

    /** Remplit le sujet ; faux si SpaceCraft ne change rien à la vue du joueur. */
    static boolean lire(LocalPlayer joueur, float partiel, Sujet s) {
        if (joueur.getVehicle() instanceof ShipEntity vaisseau) {
            BoundingBox b = vaisseau.getStorage().bounds();
            if (b == null || vaisseau.seats().seatOf(joueur.getId()) == null
                || !(vaisseau.getClientExtension() instanceof ClientShipState etat)) return false;
            double dx = b.maxX() + 1 - b.minX(), dy = b.maxY() + 1 - b.minY(), dz = b.maxZ() + 1 - b.minZ();
            ShipTransform pose = etat.renderTransform(partiel);
            pose.localToWorld(b.minX() + dx / 2, b.minY() + dy / 2, b.minZ() + dz / 2, CENTRE);
            s.genre = Sujet.Genre.VAISSEAU;
            s.x = CENTRE.x;
            s.y = CENTRE.y;
            s.z = CENTRE.z;
            s.rayon = Math.sqrt(dx * dx + dy * dy + dz * dz) / 2;
            return true;
        }
        if (FreeOrientation.isActive()) {
            s.genre = Sujet.Genre.APESANTEUR;
            s.lacet = 0.0;
            s.tangage = 0.0;
            return true;
        }
        ShipAttachment attache = ShipAttachable.of(joueur);
        if (attache == null || ClientAttachment.shipOf(joueur) == null) return false;
        s.genre = Sujet.Genre.PONT;
        s.lacet = attache.yaw;
        s.tangage = attache.pitch;
        return true;
    }

    /** Même chemin que la souris de SpaceCraft ; faux : rotation ordinaire du jeu. */
    static boolean tourner(LocalPlayer joueur, double x, double y) {
        if (FreeOrientation.isActive()) return FreeOrientation.turn(joueur, x, 0.0) && FreeOrientation.turn(joueur, 0.0, y);
        return ClientAttachment.turn(joueur, x, y);
    }

    /** Distance du premier vaisseau touché, hors celui qu'on pilote. */
    static double obstacle(Level monde, Vec3 de, Vec3 vers, @Nullable Entity pilote) {
        double plusPres = Double.POSITIVE_INFINITY;
        for (ShipEntity vaisseau : ShipManager.get(monde).ships()) {
            if (vaisseau == pilote || vaisseau.isRemoved()) continue;
            ShipRaycast.Hit touche = ShipRaycast.clip(vaisseau, de, vers);
            if (touche != null) plusPres = Math.min(plusPres, touche.distance());
        }
        return plusPres;
    }
}
