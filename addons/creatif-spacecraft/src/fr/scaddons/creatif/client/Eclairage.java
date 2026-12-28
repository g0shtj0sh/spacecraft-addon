package fr.scaddons.creatif.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import com.spacecraft.client.render.ship.ShipSectionMesh;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.client.mixin.ShipLayerMeshAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Lumière que le bâton jette autour de lui : dégradé dessiné sur les vraies faces voisines, sans moteur de lumière ni section refaite.
 * Les faces sont gardées en mémoire ; seule leur intensité est recalculée à chaque image.
 */
final class Eclairage {
    static final int MAX_SOURCE = 1500, MAX_TOTAL = 4000;
    private static final float MARGE = 1.0F, DECALAGE = 0.004F;
    private static final int RELEVE_MIN = 100, RELEVE_MAX = 500;
    /** Temps de relevé permis par image, tous porteurs réunis (ns). */
    private static final long BUDGET = 400_000;

    /** Pire temps de relevé en une image (ns) et nombre de carreaux dessinés à la dernière image : lus par les essais. */
    static long pireReleve;
    static int carreaux;

    /** Sources de cette image, pour la lumière des personnages : x, y, z du monde, niveau. */
    private static final List<double[]> LAMPES = new ArrayList<>();

    static void vider() {
        LAMPES.clear();
        carreaux = 0;
    }

    static void lampe(Vec3 monde, float niveau) { LAMPES.add(new double[] {monde.x, monde.y, monde.z, niveau}); }

    /** Niveau de lumière (0 à 15) donné par les bâtons à cet endroit : un de moins par bloc, comme dans le jeu. */
    static int niveau(double x, double y, double z) {
        double n = 0;
        for (double[] l : LAMPES) {
            double dx = l[0] - x, dy = l[1] - y, dz = l[2] - z;
            n = Math.max(n, l[3] - Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        return (int) Math.min(15, Math.round(n));
    }

    static boolean sombre() { return LAMPES.isEmpty(); }

    /** Faces autour d'une source, dans le repère du monde ou d'un vaisseau : 12 nombres par carreau, 3 par normale. */
    private static final class Faces {
        float[] p = new float[256 * 12], n = new float[256 * 3];
        int nb;
        void ajouter(Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f normale) {
            if (nb * 12 == p.length) {
                p = java.util.Arrays.copyOf(p, p.length * 2);
                n = java.util.Arrays.copyOf(n, n.length * 2);
            }
            int i = nb * 12;
            for (Vector3f v : new Vector3f[] {a, b, c, d}) { p[i++] = v.x; p[i++] = v.y; p[i++] = v.z; }
            n[nb * 3] = normale.x; n[nb * 3 + 1] = normale.y; n[nb * 3 + 2] = normale.z;
            nb++;
        }
    }

    private final float rayon;
    /** Origine entière des positions gardées : assez de précision loin du centre du monde. */
    private BlockPos origine = BlockPos.ZERO;
    private Faces monde = new Faces();
    private Vector3f sourceMonde;
    private long quandMonde;
    private ClientLevel niveauMonde;
    private int vaisseau = -1;
    private Vector3f sourceVaisseau;
    private Releve releveMonde, releveCoque;
    private final Map<Long, ShipSectionMesh> lues = new HashMap<>();
    private final Map<Long, Faces> coque = new HashMap<>();

    Eclairage(float rayon) { this.rayon = rayon; }

    /** Terrain autour de {@code s} (monde). */
    void monde(VertexConsumer c, Lot lot, ClientLevel level, Vec3 s, Vec3 camera, int rgb, float force) {
        if (niveauMonde != level) {
            niveauMonde = level;
            monde = new Faces();
            sourceMonde = null;
            releveMonde = null;
        }
        long t = net.minecraft.util.Util.getMillis(), age = t - quandMonde;
        if (releveMonde == null && (sourceMonde == null || age > RELEVE_MAX || age > RELEVE_MIN && sur(s, origine).distance(sourceMonde) > MARGE * 0.5F)) {
            quandMonde = t;
            releveMonde = new Monde(level, s);
        }
        if (releveMonde != null && releveMonde.avancer(lot)) {
            origine = ((Monde) releveMonde).o;
            sourceMonde = releveMonde.s;
            monde = releveMonde.faces;
            releveMonde = null;
        }
        Matrix4f m = new Matrix4f().translation((float) (origine.getX() - camera.x), (float) (origine.getY() - camera.y), (float) (origine.getZ() - camera.z));
        dessiner(c, lot, monde, m, sur(s, origine), rgb, force);
    }

    private static Vector3f sur(Vec3 v, BlockPos o) {
        return new Vector3f((float) (v.x - o.getX()), (float) (v.y - o.getY()), (float) (v.z - o.getZ()));
    }

    /** Coque du vaisseau autour de {@code s} (repère du vaisseau) ; une section relevée à la fois. */
    void coque(VertexConsumer c, Lot lot, ShipEntity ship, ClientShipState etat, float pt, Vector3f s, Vec3 camera, int rgb, float force) {
        if (vaisseau != ship.getId()) {
            vaisseau = ship.getId();
            sourceVaisseau = null;
            releveCoque = null;
            coque.clear();
        }
        if (sourceVaisseau == null || s.distance(sourceVaisseau) > MARGE * 0.5F) {
            sourceVaisseau = new Vector3f(s);
            lues.clear();
        }
        if (releveCoque != null && releveCoque.avancer(lot)) {
            coque.put(((Coque) releveCoque).cle, releveCoque.faces);
            releveCoque = null;
        }
        float r = rayon + MARGE;
        java.util.Set<Long> la = new java.util.HashSet<>();
        for (ShipSectionMesh sec : etat.mesh().sections()) {
            long k = sec.sectionKey();
            if (loin(s.x, SectionPos.x(k)) > r || loin(s.y, SectionPos.y(k)) > r || loin(s.z, SectionPos.z(k)) > r) continue;
            la.add(k);
            if (releveCoque != null || lot.temps <= 0 || lues.get(k) == sec) continue;
            long debut = System.nanoTime();
            releveCoque = new Coque(ship, sec, k, sourceVaisseau);
            lues.put(k, sec);
            lot.compter(System.nanoTime() - debut);
        }
        coque.keySet().retainAll(la);
        lues.keySet().retainAll(la);
        Matrix4f m = repere(etat, pt, camera);
        for (Faces f : coque.values()) dessiner(c, lot, f, m, s, rgb, force);
    }

    private static float loin(float x, int section) { return Math.max(0, Math.max((section << 4) - x, x - (section << 4) - 16)); }

    static Matrix4f repere(ClientShipState etat, float pt, Vec3 camera) {
        var t = etat.renderTransform(pt);
        Vec3 o = t.toWorld(Vec3.ZERO).subtract(camera), x = t.toWorldDir(new Vec3(1, 0, 0)), y = t.toWorldDir(new Vec3(0, 1, 0)), z = t.toWorldDir(new Vec3(0, 0, 1));
        return new Matrix4f((float) x.x, (float) x.y, (float) x.z, 0, (float) y.x, (float) y.y, (float) y.z, 0,
            (float) z.x, (float) z.y, (float) z.z, 0, (float) o.x, (float) o.y, (float) o.z, 1);
    }

    /** Carreaux encore permis pour cette image, tous porteurs réunis. */
    static final class Lot {
        int reste = MAX_TOTAL;
        private long temps = BUDGET, passe;
        private void compter(long ns) {
            temps -= ns;
            passe += ns;
            pireReleve = Math.max(pireReleve, passe);
        }
    }

    private void dessiner(VertexConsumer c, Lot lot, Faces f, Matrix4f m, Vector3f s, int rgb, float force) {
        float r2 = rayon * rayon;
        int[] a = new int[4];
        Vector3f v = new Vector3f();
        Vector3f[] coin = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        for (int q = 0; q < f.nb && lot.reste > 0; q++) {
            float nx = f.n[q * 3], ny = f.n[q * 3 + 1], nz = f.n[q * 3 + 2];
            int max = 0;
            for (int i = 0; i < 4; i++) {
                int j = q * 12 + i * 3;
                float dx = s.x - f.p[j], dy = s.y - f.p[j + 1], dz = s.z - f.p[j + 2], d2 = dx * dx + dy * dy + dz * dz;
                float dot = nx * dx + ny * dy + nz * dz, g = 1.0F - d2 / r2;
                a[i] = g <= 0 || dot <= 0 ? 0 : (int) (255 * force * g * g * (0.25F + 0.75F * dot / (float) Math.sqrt(d2 + 1.0e-6F)));
                max = Math.max(max, a[i]);
            }
            if (max < (Traits.plat ? 6 : 2)) continue;
            int min = Math.min(Math.min(a[0], a[1]), Math.min(a[2], a[3]));
            for (int i = 0; i < 4; i++) {
                int j = q * 12 + i * 3;
                m.transformPosition(v.set(f.p[j], f.p[j + 1], f.p[j + 2]));
                float e = DECALAGE + 0.0001F * v.length();
                m.transformPosition(coin[i].set(f.p[j] + nx * e, f.p[j + 1] + ny * e, f.p[j + 2] + nz * e));
            }
            // Avec shaders, une couleur par face : carreau recoupé tant que la marche se verrait.
            int n = !Traits.plat ? 1 : Math.clamp((max - min) / 8 + 1, 1, 4);
            lot.reste -= n * n;
            carreaux += n * n;
            if (n == 1) {
                int moyen = (a[0] + a[1] + a[2] + a[3]) / 4;
                for (int i = 0; i < 4; i++) Traits.point(c, coin[i], rgb, Math.min(255, Traits.plat ? moyen : a[i]));
                continue;
            }
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
                float x = (i + 0.5F) / n, y = (j + 0.5F) / n;
                int moyen = Math.min(255, Math.round((a[0] * (1 - x) + a[1] * x) * (1 - y) + (a[3] * (1 - x) + a[2] * x) * y));
                for (int k = 0; k < 4; k++)
                    Traits.point(c, v.set(sur(coin, i + (k == 1 || k == 2 ? 1 : 0), j + (k > 1 ? 1 : 0), n, n)), rgb, moyen);
            }
        }
    }

    // --- Relevés -------------------------------------------------------------------------------

    /** Relevé étalé sur plusieurs images : lire les faces, garder les bonnes, les couper en carreaux. L'ancien reste affiché en attendant. */
    private abstract class Releve {
        final Vector3f s;
        final List<Vector3f[]> quads = new ArrayList<>(), bons = new ArrayList<>();
        final List<Vector3f> normales = new ArrayList<>();
        final Map<BlockPos, Boolean> vus = new HashMap<>();
        Faces faces = new Faces();
        private int phase, i;
        private float fin = 0.25F;

        Releve(Vector3f s) { this.s = s; }

        abstract boolean plein(BlockPos p);
        /** Lit un morceau ; faux quand tout est lu. */
        abstract boolean lire();

        /** Vrai quand {@link #faces} est complet. */
        final boolean avancer(Lot lot) {
            if (lot.temps <= 0) return false;
            long debut = System.nanoTime(), t = debut;
            boolean encore = true;
            while (encore && t - debut < lot.temps) {
                encore = pas();
                t = System.nanoTime();
            }
            lot.compter(System.nanoTime() - debut);
            return !encore;
        }

        private boolean pas() {
            if (phase == 0) {
                if (!lire()) phase = 1;
            } else if (phase == 1) {
                if (i < quads.size()) garder(quads.get(i++));
                else { phase = 2; i = 0; }
            } else if (i < bons.size() && faces.nb <= MAX_SOURCE) {
                couper(faces, bons.get(i), normales.get(i), s, fin);
                i++;
            } else {
                if (faces.nb <= MAX_SOURCE || fin >= 1.0F) return false;
                faces = new Faces();
                fin *= 2;
                i = 0;
            }
            return true;
        }

        /** Garde une face proche et tournée vers la source, non cachée par un bloc plein. */
        private void garder(Vector3f[] q) {
            Vector3f n = new Vector3f(q[2]).sub(q[0]).cross(new Vector3f(q[3]).sub(q[1]));
            if (n.length() < 1.0e-5F) return;
            n.normalize();
            Vector3f milieu = new Vector3f(q[0]).add(q[1]).add(q[2]).add(q[3]).mul(0.25F), vers = new Vector3f(s).sub(milieu);
            float demi = Math.max(milieu.distance(q[0]), milieu.distance(q[1]));
            if (vers.length() - demi > rayon + MARGE || vers.dot(n) < -MARGE * 0.5F) return;
            if (cache(new Vector3f(milieu).fma(0.06F, n), s, this::plein, vus)) return;
            bons.add(q);
            normales.add(n);
        }
    }

    private final class Monde extends Releve {
        final BlockPos o;
        private final ClientLevel level;
        private final BlockStateModelSet modeles = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        private final RandomSource hasard = RandomSource.create();
        private final List<BlockStateModelPart> parts = new ArrayList<>();
        private final int r = (int) Math.ceil(rayon + MARGE);
        private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), w = new BlockPos.MutableBlockPos();
        private int x = -r, y = -r, z = -r;

        Monde(ClientLevel level, Vec3 s) {
            super(sur(s, BlockPos.containing(s)));
            this.level = level;
            o = BlockPos.containing(s);
        }

        @Override boolean plein(BlockPos q) { return level.getBlockState(q.offset(o)).isSolidRender(); }

        @Override boolean lire() {
            BlockState etat = level.getBlockState(p.setWithOffset(o, x, y, z));
            if (etat.getRenderShape() == RenderShape.MODEL && x * x + y * y + z * z <= (r + 1) * (r + 1)) bloc(etat);
            if (++z > r) { z = -r; if (++y > r) { y = -r; x++; } }
            return x <= r;
        }

        private void bloc(BlockState etat) {
            hasard.setSeed(etat.getSeed(p));
            parts.clear();
            modeles.get(etat).collectParts(hasard, parts);
            Vec3 dec = etat.getOffset(p);
            Vector3f ou = new Vector3f((float) (x + dec.x), (float) (y + dec.y), (float) (z + dec.z));
            for (Direction d : Direction.values()) {
                if (!Block.shouldRenderFace(etat, level.getBlockState(w.setWithOffset(p, d)), d)) continue;
                for (BlockStateModelPart m : parts) prendre(quads, m.getQuads(d), ou);
            }
            for (BlockStateModelPart m : parts) prendre(quads, m.getQuads(null), ou);
        }
    }

    private static void prendre(List<Vector3f[]> quads, List<BakedQuad> l, Vector3f o) {
        for (BakedQuad q : l) {
            Vector3f[] v = new Vector3f[4];
            for (int i = 0; i < 4; i++) { Vector3fc x = q.position(i); v[i] = new Vector3f(x).add(o); }
            quads.add(v);
        }
    }

    private final class Coque extends Releve {
        final long cle;
        private final ShipEntity ship;

        /** Tableaux immuables : la section peut être remplacée par SpaceCraft pendant la lecture. */
        private final List<float[]> restes = new ArrayList<>();
        private int lu;

        Coque(ShipEntity ship, ShipSectionMesh sec, long cle, Vector3f s) {
            super(s);
            this.ship = ship;
            this.cle = cle;
            for (ChunkSectionLayer couche : ShipSectionMesh.LAYERS) {
                ShipLayerMesh mesh = couche == ChunkSectionLayer.TRANSLUCENT ? null : sec.layer(couche);
                if (mesh != null) restes.add(((ShipLayerMeshAccessor) (Object) mesh).sca$positions());
            }
        }

        @Override boolean plein(BlockPos p) { return ship.getBlockState(p).isSolidRender(); }
        @Override boolean lire() {
            if (restes.isEmpty()) return false;
            float[] t = restes.getLast();
            float r = rayon + MARGE;
            for (int n = 0; n < 32 && lu + 12 <= t.length; n++, lu += 12) {
                if (hors(t, 0, s.x, r) || hors(t, 1, s.y, r) || hors(t, 2, s.z, r)) continue;
                Vector3f[] v = new Vector3f[4];
                for (int i = 0; i < 4; i++) v[i] = new Vector3f(t[lu + i * 3], t[lu + i * 3 + 1], t[lu + i * 3 + 2]);
                quads.add(v);
            }
            if (lu + 12 > t.length) { restes.removeLast(); lu = 0; }
            return true;
        }

        private boolean hors(float[] t, int axe, float s, float r) {
            float a = t[lu + axe] - s, b = t[lu + axe + 3] - s, c = t[lu + axe + 6] - s, d = t[lu + axe + 9] - s;
            return a < -r && b < -r && c < -r && d < -r || a > r && b > r && c > r && d > r;
        }
    }

    private static boolean cache(Vector3f a, Vector3f s, Predicate<BlockPos> plein, Map<BlockPos, Boolean> vus) {
        float l = a.distance(s);
        int pas = (int) (l / 0.3F);
        BlockPos fin = BlockPos.containing(s.x, s.y, s.z), avant = null;
        for (int i = 0; i < pas; i++) {
            Vector3f p = new Vector3f(a).lerp(s, i / (float) pas);
            BlockPos b = BlockPos.containing(p.x, p.y, p.z);
            if (b.equals(avant)) continue;
            avant = b;
            if (b.equals(fin)) return false;
            if (vus.computeIfAbsent(b, plein::test)) return true;
        }
        return false;
    }

    private static void couper(Faces f, Vector3f[] q, Vector3f n, Vector3f s, float fin) {
        float u = Math.max(q[0].distance(q[1]), q[3].distance(q[2])), v = Math.max(q[1].distance(q[2]), q[0].distance(q[3]));
        float d = Math.max(0, new Vector3f(q[0]).add(q[2]).mul(0.5F).distance(s) - Math.max(u, v) * 0.5F);
        float cote = d < 1.5F ? fin : Math.max(fin, 0.5F);
        int nu = Math.clamp((int) Math.ceil(u / cote - 0.01F), 1, 32), nv = Math.clamp((int) Math.ceil(v / cote - 0.01F), 1, 32);
        for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++)
            f.ajouter(sur(q, i, j, nu, nv), sur(q, i + 1, j, nu, nv), sur(q, i + 1, j + 1, nu, nv), sur(q, i, j + 1, nu, nv), n);
    }

    private static Vector3f sur(Vector3f[] q, int i, int j, int nu, int nv) {
        float x = i / (float) nu, y = j / (float) nv;
        return new Vector3f(q[0]).lerp(q[1], x).lerp(new Vector3f(q[3]).lerp(q[2], x), y);
    }

    /** Reçoit les faces que SpaceCraft enverrait à l'écran et ne garde que les positions proches de la source. */
}
