package fr.scaddons.horizon.client;

import com.spacecraft.client.render.ship.ShipEntityRenderer;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.math.ShipTransform;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Vaisseaux à l'écran, en boîtes orientées vues de la caméra : c'est là, et là seulement, que rien ne doit s'effacer. */
final class Boites {
    static final int MAX = 16;
    /** Marge autour de la coque (blocs) : balancement de la caméra, précision de la profondeur au loin. */
    private static final float MARGE = 1.5F;

    /** Centre (depuis la caméra, axes du monde), demi-tailles, rotation du vaisseau, distance du point le plus loin. */
    record Boite(float x, float y, float z, float dx, float dy, float dz, Quaternionf q, float loin) {}

    private Boites() { }

    /** Vrais vaisseaux et images lointaines dont une partie dépasse cette distance, les plus gros à l'écran d'abord. */
    static List<Boite> auDela(float distance) {
        Minecraft mc = Minecraft.getInstance();
        List<Boite> l = new ArrayList<>();
        if (mc.level == null) return l;
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        float partiel = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (ShipEntity s : ShipManager.get(mc.level).ships()) {
            BoundingBox b = s.getStorage().bounds();
            if (s.isRemoved() || b == null) continue;
            b = ShipEntityRenderer.withWheels(s, b);
            ShipTransform t = s.getClientExtension() instanceof ClientShipState c ? c.renderTransform(partiel) : s.getTransform();
            Vector3d m = t.localToWorld(new Vector3d((b.minX() + b.maxX() + 1) / 2.0, (b.minY() + b.maxY() + 1) / 2.0, (b.minZ() + b.maxZ() + 1) / 2.0), new Vector3d());
            ajouter(l, distance, (float) (m.x - cam.x), (float) (m.y - cam.y), (float) (m.z - cam.z), b.getXSpan() / 2F + MARGE, b.getYSpan() / 2F + MARGE, b.getZSpan() / 2F + MARGE, new Quaternionf(t.rotation()));
        }
        Lointains.boites((x, y, z, dx, dy, dz, q) -> ajouter(l, distance, x, y, z, dx + MARGE, dy + MARGE, dz + MARGE, q));
        l.sort(Comparator.comparingDouble(b -> Math.sqrt(b.x * b.x + b.y * b.y + b.z * b.z) / (b.dx + b.dy + b.dz)));
        return l.size() > MAX ? l.subList(0, MAX) : l;
    }

    interface Sortie { void ajouter(float x, float y, float z, float dx, float dy, float dz, Quaternionf q); }

    private static void ajouter(List<Boite> l, float distance, float x, float y, float z, float dx, float dy, float dz, Quaternionf q) {
        float loin = (float) (Math.sqrt(x * x + y * y + z * z) + Math.sqrt(dx * dx + dy * dy + dz * dz));
        if (loin > distance) l.add(new Boite(x, y, z, dx, dy, dz, q, loin));
    }
}
