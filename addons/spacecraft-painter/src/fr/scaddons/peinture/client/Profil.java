package fr.scaddons.peinture.client;

import com.spacecraft.content.block.WindowBlock;
import com.spacecraft.content.block.armor.ArmorShapeBlock;
import com.spacecraft.content.block.armor.shape.ShapeGeometry;
import com.spacecraft.grid.construction.BuildStage;
import fr.scaddons.socle.verre.PaintColor;
import fr.scaddons.peinture.PaintOps;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Les faces d'une forme (bloc plein, pente, coin, demi-bloc…) vues par les textures connectées : leur plan, leurs arêtes
 * et, juste derrière chaque demi-arête, le point où chercher la suite de la surface. Géométrie lue chez SpaceCraft.
 */
final class Profil {
    /** Place du premier bit de coin dans un masque (les demi-arêtes d'abord : 2 par arête). */
    static final int COINS = 12;
    /** Premier bit « l'arête file droit chez le voisin » (2 par arête : début, fin). */
    static final int SUITES = COINS + 5;
    private static final double PAS = 0.02;
    private static final Profil PLEIN = new Profil(cube(), true), AUCUN = new Profil(List.of(), false);
    private static final ConcurrentHashMap<BlockState, Profil> PROFILS = new ConcurrentHashMap<>();

    final Face[] faces;
    final boolean plein;

    private Profil(List<Face> faces, boolean plein) {
        this.faces = faces.toArray(new Face[0]);
        this.plein = plein;
    }

    /** Profil d'un bloc terminé d'armure ou d'une de nos vitres ; aucune face pour tout le reste. */
    static Profil de(BlockState s) {
        if (!(PaintOps.armure(s) || PaintOps.vitreNous(s)) || !BuildStage.isComplete(s)) return AUCUN;
        if (s.hasProperty(PaintColor.PROPERTY) && s.getValue(PaintColor.PROPERTY) == PaintColor.NONE) return AUCUN;
        if (!(s.getBlock() instanceof ArmorShapeBlock forme)) return s.isSolidRender() || s.getBlock() instanceof WindowBlock ? PLEIN : AUCUN;
        Profil p = PROFILS.get(s);
        if (p == null) {
            List<Face> f = new ArrayList<>();
            for (ShapeGeometry.Face g : forme.geometry(s).faces()) f.add(new Face(f.size(), g.vertices(), g.normal(), g.boundary()));
            PROFILS.put(s, p = new Profil(f, false));
        }
        return p;
    }

    private static List<Face> cube() {
        List<Face> out = new ArrayList<>();
        for (Direction d : Direction.values()) {
            double[] n = {d.getStepX(), d.getStepY(), d.getStepZ()};
            int a = d.getAxis().ordinal(), b = (a + 1) % 3, c = (a + 2) % 3;
            double[][] v = new double[4][3];
            for (int i = 0; i < 4; i++) {
                int k = n[a] > 0 ? i : 3 - i;
                v[i][a] = n[a] > 0 ? 1 : 0;
                v[i][b] = k == 1 || k == 2 ? 1 : 0;
                v[i][c] = k >= 2 ? 1 : 0;
            }
            out.add(new Face(out.size(), v, n, d));
        }
        return out;
    }

    /** Point juste au-delà d'une arête ou d'un coin : décalage de la case voisine, et place dans cette case. */
    record Sonde(int dx, int dy, int dz, double x, double y, double z) {
        static Sonde de(double[] p, double[] n) {
            int[] c = new int[3];
            for (int i = 0; i < 3; i++) c[i] = (int) Math.floor(p[i] - n[i] * 0.001);
            return new Sonde(c[0], c[1], c[2], p[0] - c[0], p[1] - c[1], p[2] - c[2]);
        }

        boolean dehors() {
            return dx != 0 || dy != 0 || dz != 0;
        }
    }

    static final class Face {
        final int numero;
        final double[][] sommets;
        final double[] n;
        final double plan;
        /** Face posée sur le bord de la case (cachable par le bloc d'en face), sinon null. */
        final Direction bord;
        /** Vers l'extérieur de chaque arête, dans le plan de la face. */
        final double[][] dehors;
        /** 2 par arête, dans l'ordre des sommets. */
        final Sonde[] cotes;
        /** 1 par sommet, null si l'angle n'est pas droit. */
        final Sonde[] coins;
        /** 2 par sommet : à peine passé ses deux arêtes, le voisin est-il coupé en biais ? */
        final Sonde[] biais;
        /** 4 par arête (début, fin) : dans son prolongement, côté surface puis côté vide. */
        final Sonde[] suites;
        /** Projetée sur la texture, la face couvre tout le bloc. */
        final boolean carre;
        final Projection projection;

        Face(int numero, double[][] v, double[] n, Direction bord) {
            this.numero = numero;
            this.sommets = v;
            this.n = n;
            this.bord = bord;
            this.plan = dot(n, v[0]);
            this.projection = Projection.de(n[0], n[1], n[2]);
            int k = v.length;
            dehors = new double[k][];
            cotes = new Sonde[k * 2];
            coins = new Sonde[k];
            biais = new Sonde[k * 2];
            suites = new Sonde[k * 4];
            for (int i = 0; i < k; i++) {
                double[] a = v[i], b = v[(i + 1) % k], e = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
                double l = Math.sqrt(dot(e, e));
                dehors[i] = new double[] {(e[1] * n[2] - e[2] * n[1]) / l, (e[2] * n[0] - e[0] * n[2]) / l, (e[0] * n[1] - e[1] * n[0]) / l};
                for (int j = 0; j < 2; j++) {
                    double t = .25 + .5 * j;
                    double[] p = new double[3];
                    for (int x = 0; x < 3; x++) p[x] = a[x] + e[x] * t + dehors[i][x] * PAS;
                    cotes[i * 2 + j] = Sonde.de(p, n);
                    for (int cote = 0; cote < 2; cote++) {
                        double[] q = new double[3];
                        for (int x = 0; x < 3; x++) q[x] = (j == 0 ? a : b)[x] + (j == 0 ? -PAS : PAS) * e[x] / l + (cote == 0 ? -.2 : .2) * PAS * dehors[i][x];
                        suites[i * 4 + j * 2 + cote] = Sonde.de(q, n);
                    }
                }
            }
            boolean c = k == 4;
            for (int i = 0; i < k; i++) {
                double[] o1 = dehors[(i + k - 1) % k], o2 = dehors[i];
                if (Math.abs(dot(o1, o2)) < 1e-4) {
                    double[] p = new double[3];
                    for (int x = 0; x < 3; x++) p[x] = v[i][x] + (o1[x] + o2[x]) * PAS;
                    coins[i] = Sonde.de(p, n);
                    for (int j = 0; j < 2; j++) {
                        double[] q = new double[3];
                        for (int x = 0; x < 3; x++) q[x] = v[i][x] + (j == 0 ? o1[x] - .4 * o2[x] : o2[x] - .4 * o1[x]) * PAS;
                        biais[i * 2 + j] = Sonde.de(q, n);
                    }
                }
                double u = projection.u(v[i]), w = projection.v(v[i]);
                c &= Math.min(u, 1 - u) < 1e-4 && Math.min(w, 1 - w) < 1e-4;
            }
            carre = c;
        }

        /** Cette face contient-elle le point, vu depuis une face de même normale ? */
        boolean contient(double[] n2, Sonde s) {
            if (Math.abs(n[0] - n2[0]) + Math.abs(n[1] - n2[1]) + Math.abs(n[2] - n2[2]) > 1e-3) return false;
            if (Math.abs(n[0] * s.x + n[1] * s.y + n[2] * s.z - plan) > 1e-3) return false;
            for (int i = 0; i < sommets.length; i++) {
                double[] a = sommets[i], o = dehors[i];
                if (o[0] * (s.x - a[0]) + o[1] * (s.y - a[1]) + o[2] * (s.z - a[2]) > 1e-4) return false;
            }
            return true;
        }
    }

    static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    /** Projection de la texture sur l'axe dominant d'une face (une pente à 45 degrés comme un mur) : u vers la droite, v vers le bas. */
    record Projection(int axeU, int axeV, int su, int sv) {
        static Projection de(double nx, double ny, double nz) {
            double ax = Math.abs(nx), ay = Math.abs(ny), az = Math.abs(nz);
            if (ay > Math.max(ax, az) + 0.05) return new Projection(0, 2, 1, ny > 0 ? 1 : -1); // dessus, dessous
            boolean nordSud = az >= ax - 0.01;
            return new Projection(nordSud ? 0 : 2, 1, nordSud ? (nz < 0 ? -1 : 1) : nx > 0 ? -1 : 1, -1);
        }

        double u(double[] p) {
            return su > 0 ? p[axeU] : 1 - p[axeU];
        }

        double v(double[] p) {
            return sv > 0 ? p[axeV] : 1 - p[axeV];
        }
    }
}
