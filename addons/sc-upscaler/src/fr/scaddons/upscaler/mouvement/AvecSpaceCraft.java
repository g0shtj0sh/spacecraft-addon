package fr.scaddons.upscaler.mouvement;

import com.spacecraft.client.remote.ClientCameraView;
import com.spacecraft.client.remote.ClientRemoteView;
import java.util.Objects;
import com.spacecraft.client.ship.ClientDocking;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.client.ship.ClientWheels;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.ship.attach.ShipAttachment;
import com.spacecraft.ship.dock.LocalTransform;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.ship.wheel.WheelGeometry;
import com.spacecraft.ship.wheel.WheelSet;
import fr.scaddons.upscaler.moteur.Purescale;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Lit les poses de rendu de SpaceCraft, sans rien y changer. Chargée seulement si le mod est présent. */
final class AvecSpaceCraft {
    /** Une carte est refaite dès l'image suivante, sauf si la refaire coûte cher : au plus un vingtième du temps y passe. */
    private static final int PART = 20;
    /** S'asseoir ou monter à bord change de repère : une autre identité évite un faux mouvement d'une image. */
    private static final long ASSIS = 1L << 40, DEBOUT = 1L << 41;
    /** Le sol touche le bas de la roue : il garde son propre mouvement. */
    private static final double SOL = 0.06;
    private static final double TUBE = 3 / 16.0;

    private static final class Carte {
        Object blocs;
        long version, prete;
        CartePleine cases;
    }

    private static final Int2ObjectOpenHashMap<Carte> CARTES = new Int2ObjectOpenHashMap<>();
    private static final Vector3d P = new Vector3d();
    private static final Quaterniond Q = new Quaterniond();
    private static final double[] CENTRE = new double[3];
    private static ShipManager vaisseaux;
    private static float partiel;
    private static int images;
    private static boolean piecesEnPanne;

    private AvecSpaceCraft() {
    }

    static void oublier() {
        CARTES.clear();
        vaisseaux = null;
    }

    /** Têtes d'articulation comprises : ce sont aussi des ShipEntity. */
    static void vaisseaux(Level monde, float partielImage, Suivi suivi) {
        vaisseaux = ShipManager.get(monde);
        partiel = partielImage;
        if (++images % 600 == 0) CARTES.keySet().removeIf(id -> vaisseaux.byId(id) == null);
        for (ShipEntity v : vaisseaux.ships()) {
            BoundingBox b = v.getStorage().bounds();
            ShipTransform t = b == null || v.isRemoved() ? null : pose(v, partiel);
            Objet o = t == null ? null : suivi.objet(v.getId(), true);
            if (o != null) poser(o, t).boite(b.minX(), b.minY(), b.minZ(), b.maxX() + 1.0, b.maxY() + 1.0, b.maxZ() + 1.0);
        }
    }

    /** 0 si le joueur voit par ses yeux, sinon un nombre propre à la caméra ou au drone regardé. */
    static int vueDeportee() {
        if (ClientCameraView.isActive()) return Objects.hashCode(ClientCameraView.camera()) | 1;
        return ClientRemoteView.isViewing() ? 2 : 0;
    }

    static boolean estVaisseau(Entity e) {
        return e instanceof ShipEntity;
    }

    /** Entité assise ou debout à bord : elle suit le repère du vaisseau. Faux si elle n'est pas à bord. */
    static boolean aBord(Entity e, float partiel, Suivi suivi) {
        if (e.getVehicle() instanceof ShipEntity v) {
            BlockPos siege = v.seats().seatOf(e.getId());
            ShipTransform t = siege == null ? null : pose(v, partiel);
            if (t == null) return false;
            Objet o = suivi.objet(ASSIS | e.getId(), false);
            double x = siege.getX() + 0.5, y = siege.getY(), z = siege.getZ() + 0.5;
            if (o != null) poser(o, t).boite(x - 0.9, y - 0.2, z - 0.9, x + 0.9, y + 2.0, z + 0.9);
            return true;
        }
        ShipAttachment attache = ShipAttachable.of(e);
        if (attache == null || attache.prevFeet == null || attache.curFeet == null) return false;
        ShipEntity v = ShipManager.get(e.level()).byId(attache.shipId);
        ShipTransform t = v == null ? null : pose(v, partiel);
        if (t == null) return false;
        Objet o = suivi.objet(DEBOUT | e.getId(), false);
        if (o == null) return true;
        Vec3 pieds = attache.renderFeet(partiel);
        double r = e.getBbWidth() / 2 + Mobiles.MARGE;
        // Même repère que le vaisseau, mais centré sur les pieds : un pas à bord compte aussi.
        Q.set(t.rotation()).transform(P.set(pieds.x, pieds.y, pieds.z).sub(t.centerOfMass())).add(t.position());
        o.poser(P.x, P.y, P.z, Q.x, Q.y, Q.z, Q.w, 0, 0, 0).boite(-r, -Mobiles.MARGE, -r, r, e.getBbHeight() + Mobiles.MARGE, r);
        return true;
    }

    private static ShipTransform pose(ShipEntity v, float partiel) {
        return v.getClientExtension() instanceof ClientShipState etat && !Double.isNaN(etat.playbackTick()) ? etat.renderTransform(partiel) : null;
    }

    private static Objet poser(Objet o, ShipTransform t) {
        return o.poser(t.position().x(), t.position().y(), t.position().z(), t.rotation().x(), t.rotation().y(), t.rotation().z(), t.rotation().w(),
            t.centerOfMass().x(), t.centerOfMass().y(), t.centerOfMass().z());
    }

    /** Pour un vaisseau qui bouge : ses cases pleines, puis ce qui dépasse de ses cases. */
    static void details(Objet o) {
        ShipEntity v = vaisseaux == null ? null : vaisseaux.byId((int) o.id);
        if (v == null) return;
        o.carte = carte(v);
        if (piecesEnPanne) return;
        try {
            roues(o);
            piston(o);
        } catch (LinkageError | RuntimeException e) {   // classes internes de SpaceCraft : leur absence ne coupe que ce détail
            piecesEnPanne = true;
            o.nombreParties = 0;
            Purescale.LOGGER.warn("[SC Upscaler] roues et pistons suivis comme le décor", e);
        }
    }

    /** Une boîte juste autour de chaque roue, à sa hauteur de suspension et à son braquage du moment. */
    private static void roues(Objet o) {
        ClientWheels.Wheels roues = ClientWheels.of((int) o.id);
        if (roues == null) return;
        for (int i = 0; i < roues.specs.size(); i++) {
            WheelSet.Spec s = roues.specs.get(i);
            WheelGeometry.center(s, roues.compression(i, partiel), CENTRE);
            double r = s.size().definition().radius(), l = s.size().definition().width() / 2, a = Math.abs(roues.steer(i, partiel));
            double c = Math.cos(a), n = Math.sin(a), long_ = r * c + l * n, large = r * n + l * c;
            // Du carter au flanc extérieur le long de l'axe ; le bas est relevé, le reste est serré sur la roue.
            double dedans = WheelGeometry.lateralOffset(s.size()) - 0.5, milieu = (large - dedans) / 2, demi = (large + dedans) / 2;
            double fx = s.axisY() * s.upZ() - s.axisZ() * s.upY(), fy = s.axisZ() * s.upX() - s.axisX() * s.upZ(), fz = s.axisX() * s.upY() - s.axisY() * s.upX();
            double x = CENTRE[0] + s.axisX() * milieu + s.upX() * SOL / 2, y = CENTRE[1] + s.axisY() * milieu + s.upY() * SOL / 2, z = CENTRE[2] + s.axisZ() * milieu + s.upZ() * SOL / 2;
            double h = r - SOL / 2;
            double ex = Math.abs(fx) * long_ + Math.abs(s.axisX()) * demi + Math.abs(s.upX()) * h;
            double ey = Math.abs(fy) * long_ + Math.abs(s.axisY()) * demi + Math.abs(s.upY()) * h;
            double ez = Math.abs(fz) * long_ + Math.abs(s.axisZ()) * demi + Math.abs(s.upZ()) * h;
            o.partie(x - ex, y - ey, z - ez, x + ex, y + ey, z + ez);
        }
    }

    /** Tube d'un piston, dessiné par sa tête et dans son repère. */
    private static void piston(Objet o) {
        ClientDocking.PistonHead tete = ClientDocking.pistonHead((int) o.id);
        double sortie = tete == null ? 0 : ClientDocking.renderValue(tete, partiel);
        if (!(sortie > 0.01)) return;
        LocalTransform versTete = tete.joint().zero().inverse();
        Vector3d a = new Vector3d(tete.joint().axis().origin()), b = new Vector3d(a).fma(-sortie, tete.joint().axis().axis());
        versTete.apply(a, a);
        versTete.apply(b, b);
        // Élargie en travers de l'axe seulement, le bout ne déborde pas sur la base.
        double tx = Math.abs(a.x - b.x) > 0.5 * sortie ? 0 : TUBE, ty = Math.abs(a.y - b.y) > 0.5 * sortie ? 0 : TUBE, tz = Math.abs(a.z - b.z) > 0.5 * sortie ? 0 : TUBE;
        o.partie(Math.min(a.x, b.x) - tx, Math.min(a.y, b.y) - ty, Math.min(a.z, b.z) - tz, Math.max(a.x, b.x) + tx, Math.max(a.y, b.y) + ty, Math.max(a.z, b.z) + tz);
    }

    /** Les blocs sur plusieurs cases comptent en entier : le vaisseau range un état dans chacune de leurs cases. */
    private static CartePleine carte(ShipEntity v) {
        var blocs = v.getStorage();
        BoundingBox b = blocs.bounds();
        if (b == null) return null;
        long version = blocs.modificationCount(), debut = System.nanoTime();
        Carte c = CARTES.get(v.getId());
        if (c == null) CARTES.put(v.getId(), c = new Carte());
        else if (c.blocs == blocs && (c.version == version || debut < c.prete)) return c.cases;
        CartePleine cases = CartePleine.mots(b.maxX() - b.minX() + 1L, b.maxY() - b.minY() + 1L, b.maxZ() - b.minZ() + 1L) < 0 ? null
            : new CartePleine(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
        if (cases != null) blocs.forEachBlock((x, y, z, etat) -> cases.remplir(x, y, z));
        c.blocs = blocs;
        c.version = version;
        c.cases = cases;
        long fin = System.nanoTime();
        c.prete = fin + PART * (fin - debut);
        return cases;
    }
}
