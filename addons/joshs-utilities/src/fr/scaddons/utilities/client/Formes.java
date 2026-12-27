package fr.scaddons.utilities.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.spacecraft.ship.*;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.utilities.Utilities;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.world.level.Level;
import org.joml.*;

/** Bulle et volume de chaque vaisseau : calculés à part, sur un seul fil peu prioritaire, et seulement quand un effet en a besoin. */
final class Formes {
    private Formes() { }
    static final int CASES_MAX = 12_000_000; private static final long REFAIRE = 5_000_000_000L;
    private static final ExecutorService FIL = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "Josh's Utilities formes"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    private static final Map<Integer, Forme> FORMES = new HashMap<>();

    /** Bulle du bouclier, gardée par la carte graphique. */
    static final class Peau { GpuBuffer sommets; int nombre; float[] min, max; private float[] centres;
        /** Centre de plaque le plus proche d'un bloc : c'est là que le choc se voit. */
        Vector3f proche(Vector3f b) { int m = 0; float d = 1e30F; for (int i = 0; i < centres.length; i += 3) { float e = b.distanceSquared(centres[i], centres[i + 1], centres[i + 2]); if (e < d) { d = e; m = i; } } return new Vector3f(centres[m], centres[m + 1], centres[m + 2]); }
    }
    /** Distance signée à la coque, dans le repère du vaisseau. L'intérieur fermé compte comme plein : le voile n'entre pas dans une cabine. */
    record Volume(Grille g, int x, int y, int z) implements Voile.Forme {
        @Override public float a(float px, float py, float pz) {
            float u = px - x - .5F, v = py - y - .5F, w = pz - z - .5F, a = java.lang.Math.clamp(u, 0, g.nx - 1), b = java.lang.Math.clamp(v, 0, g.ny - 1), c = java.lang.Math.clamp(w, 0, g.nz - 1);
            float d = g.lire(a, b, c); if (a == u && b == v && c == w) return d; u -= a; v -= b; w -= c; return d + (float) java.lang.Math.sqrt(u * u + v * v + w * w);
        }
    }
    private static final class Tache<T> { T fini; private Future<T> cours; private ShipBlockStorage source; private long version = -1, fait;
        /** Relance le calcul si le vaisseau a changé, au plus toutes les 5 s ; l'ancien résultat sert en attendant. Rend le nouveau résultat une seule fois. */
        T suivre(ShipBlockStorage s, java.util.function.Function<int[], T> f) {
            long t = System.nanoTime();
            if (cours != null) { if (!cours.isDone()) return null; Future<T> c = cours; cours = null; fait = t; try { return c.get(); } catch (Exception e) { Utilities.LOG.warn("Forme d'un vaisseau : calcul impossible", e); return null; } }
            if (s == source && s.modificationCount() == version || version >= 0 && t - fait < REFAIRE || s.isEmpty()) return null;
            source = s; version = s.modificationCount(); int[] c = new int[s.blockCount() * 3], n = {0}; s.forEachBlock((x, y, z, e) -> { if (n[0] + 3 <= c.length) { c[n[0]++] = x; c[n[0]++] = y; c[n[0]++] = z; } }); int[] cases = n[0] == c.length ? c : Arrays.copyOf(c, n[0]);
            cours = FIL.submit(() -> f.apply(cases)); return null;
        }
    }
    private static final class Forme { final Tache<Enveloppe.Bulle> bulle = new Tache<>(); final Tache<Volume> volume = new Tache<>(); Peau peau; long vu; }

    static Peau peau(ShipEntity v) {
        Forme f = FORMES.computeIfAbsent(v.getId(), k -> new Forme()); f.vu = System.nanoTime(); Enveloppe.Bulle b = f.bulle.suivre(v.getStorage(), Enveloppe::calculer);
        if (b != null) { Peau p = new Peau(); p.nombre = b.sommets().length / Enveloppe.NOMBRES; p.min = b.min(); p.max = b.max(); int k = Enveloppe.NOMBRES * 12; p.centres = new float[p.nombre / 12 * 3]; for (int i = 0; i < p.centres.length; i += 3) System.arraycopy(b.sommets(), i / 3 * k + 6, p.centres, i, 3); if (p.nombre > 0) p.sommets = tampon("Bouclier", GpuBuffer.USAGE_VERTEX, b.sommets()); jeter(f); f.peau = p; }
        return f.peau;
    }
    static Volume volume(ShipEntity v) {
        Forme f = FORMES.computeIfAbsent(v.getId(), k -> new Forme()); f.vu = System.nanoTime(); Volume n = f.volume.suivre(v.getStorage(), Formes::remplir); if (n != null) f.volume.fini = n; return f.volume.fini;
    }
    private static Volume remplir(int[] c) {
        int[] a = {1 << 30, 1 << 30, 1 << 30}, b = {-(1 << 30), -(1 << 30), -(1 << 30)}; for (int i = 0; i < c.length; i++) { a[i % 3] = java.lang.Math.min(a[i % 3], c[i]); b[i % 3] = java.lang.Math.max(b[i % 3], c[i]); }
        int m = 5, nx = b[0] - a[0] + 1 + 2 * m, ny = b[1] - a[1] + 1 + 2 * m, nz = b[2] - a[2] + 1 + 2 * m; if ((long) nx * ny * nz > CASES_MAX) return null;
        boolean[] plein = new boolean[nx * ny * nz], dehors = new boolean[plein.length]; for (int i = 0; i < c.length; i += 3) plein[((c[i] - a[0] + m) * ny + c[i + 1] - a[1] + m) * nz + c[i + 2] - a[2] + m] = true;
        int[] pile = new int[1024]; int h = 1; dehors[0] = true;
        while (h > 0) { int i = pile[--h], z = i % nz, y = i / nz % ny, x = i / nz / ny; for (int k = 0; k < 6; k++) { int s = (k & 1) * 2 - 1, u = x + (k < 2 ? s : 0), v = y + (k > 1 && k < 4 ? s : 0), w = z + (k > 3 ? s : 0); if (u < 0 || v < 0 || w < 0 || u >= nx || v >= ny || w >= nz) continue; int j = (u * ny + v) * nz + w; if (dehors[j] || plein[j]) continue; dehors[j] = true; if (h == pile.length) pile = Arrays.copyOf(pile, h * 2); pile[h++] = j; } }
        for (int i = 0; i < plein.length; i++) plein[i] = !dehors[i]; return new Volume(Grille.volume(nx, ny, nz, plein), a[0] - m, a[1] - m, a[2] - m);
    }
    static GpuBuffer tampon(String nom, int usage, float[] f) { ByteBuffer b = ByteBuffer.allocateDirect(f.length * 4).order(ByteOrder.nativeOrder()); b.asFloatBuffer().put(f); return RenderSystem.getDevice().createBuffer(() -> nom, usage, b); }
    private static void jeter(Forme f) { if (f.peau != null && f.peau.sommets != null) f.peau.sommets.close(); f.peau = null; }
    static void menage(Level l) { long t = System.nanoTime(); FORMES.entrySet().removeIf(e -> { if (l != null && t - e.getValue().vu < 30_000_000_000L) return false; jeter(e.getValue()); return true; }); }
}
