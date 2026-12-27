package fr.scaddons.utilities.client;

import java.util.*;

/**
 * Bulle du bouclier : entre un ovale et la silhouette adoucie du vaisseau, découpée en plaques à peu près hexagonales. Copie de effets/enveloppe.py.
 * Calculée une seule fois par forme de vaisseau, hors du fil principal, puis gardée par la carte graphique.
 */
public final class Enveloppe {
    /** Nombres par sommet : position 3, normale 3, centre de plaque 3, normale du centre 3, bord (0) ou centre (1), hasard. */
    public static final int NOMBRES = 14;
    static final double SUIVI = .62, PLAQUE = 2.2; static final int PLAQUES_MAX = 1400, DIRECTIONS = 160;
    /** min et max : boîte de la bulle, repère du vaisseau. */
    public record Bulle(float[] sommets, float[] min, float[] max, int plaques) { }

    private final Grille f, gx, gy, gz;
    private Enveloppe(Grille f) { this.f = f; gx = f.pente(0); gy = f.pente(1); gz = f.pente(2); }

    /** cases : x, y, z de chaque bloc du vaisseau. */
    public static Bulle calculer(int[] cases) {
        int n = cases.length / 3; int[] a = {1 << 30, 1 << 30, 1 << 30}, b = {-(1 << 30), -(1 << 30), -(1 << 30)}; for (int i = 0; i < cases.length; i++) { a[i % 3] = Math.min(a[i % 3], cases[i]); b[i % 3] = Math.max(b[i % 3], cases[i] + 1); }
        // coins utiles : ceux des cases du bord seulement
        Set<Long> pleines = new HashSet<>(n * 2); for (int i = 0; i < n; i++) pleines.add(cle(cases[i * 3], cases[i * 3 + 1], cases[i * 3 + 2])); Set<Long> vus = new HashSet<>(); List<double[]> coins = new ArrayList<>();
        for (int i = 0; i < n; i++) { int x = cases[i * 3], y = cases[i * 3 + 1], z = cases[i * 3 + 2]; if (pleines.contains(cle(x + 1, y, z)) && pleines.contains(cle(x - 1, y, z)) && pleines.contains(cle(x, y + 1, z)) && pleines.contains(cle(x, y - 1, z)) && pleines.contains(cle(x, y, z + 1)) && pleines.contains(cle(x, y, z - 1))) continue;
            for (int k = 0; k < 8; k++) { int u = x + (k & 1), v = y + (k >> 1 & 1), w = z + (k >> 2); if (vus.add(cle(u, v, w))) coins.add(new double[]{u, v, w}); } }
        double[] c = new double[3], r = new double[3]; for (int k = 0; k < 3; k++) { c[k] = (a[k] + b[k]) / 2.0; r[k] = (b[k] - a[k]) / 2.0 + (k == 1 ? 1.2 : 0); } double petit = r.clone()[0]; { double[] t = r.clone(); Arrays.sort(t); petit = t[1]; }
        double e = 0; for (double[] q : coins) e = Math.max(e, norme(q[0], q[1], q[2], c, r)); for (int k = 0; k < 3; k++) r[k] = r[k] * e + .5;
        double pas = Math.max(1, Math.max(b[0] - a[0], Math.max(b[1] - a[1], b[2] - a[2])) / 56.0); int M = (int) Math.ceil(1.1 * petit / pas) + 5; int[] g = new int[3]; double[] dec = new double[3]; for (int k = 0; k < 3; k++) { g[k] = (int) Math.ceil((b[k] - a[k]) / pas) + 2 * M; dec[k] = a[k] - M * pas + pas / 2; }
        int nx = g[0], ny = g[1], nz = g[2], N = nx * ny * nz; boolean[] gros = new boolean[N]; for (int i = 0; i < n; i++) gros[(((int) ((cases[i * 3] - a[0]) / pas) + M) * ny + (int) ((cases[i * 3 + 1] - a[1]) / pas) + M) * nz + (int) ((cases[i * 3 + 2] - a[2]) / pas) + M] = true;
        // silhouette gonflée puis dégonflée : bouche les creux
        double R = .55 * petit / pas; Grille d = Grille.distance(nx, ny, nz, gros); for (int i = 0; i < N; i++) gros[i] = !(d.d[i] <= R); d = Grille.distance(nx, ny, nz, gros); for (int i = 0; i < N; i++) d.d[i] = (float) ((R - d.d[i]) * pas); d.flou(.22 * petit / pas);
        // film tendu sur les pointes : aucun creux
        Grille t = new Grille(nx, ny, nz); double[][] dir = new double[DIRECTIONS][]; for (int k = 0; k < DIRECTIONS; k++) { double ph = Math.acos(1 - 2 * (k + .5) / DIRECTIONS), th = Math.PI * (1 + Math.sqrt(5)) * (k + .5); double[] v = {Math.cos(th) * Math.sin(ph), Math.cos(ph), Math.sin(th) * Math.sin(ph), -1e9}; for (double[] q : coins) v[3] = Math.max(v[3], q[0] * v[0] + q[1] * v[1] + q[2] * v[2]); dir[k] = v; }
        Arrays.fill(t.d, -1e9F); for (double[] v : dir) { float vz = (float) (v[2] * pas); for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) { float s = (float) ((x * pas + dec[0]) * v[0] + (y * pas + dec[1]) * v[1] + dec[2] * v[2] - v[3]); int o = t.i(x, y, 0); for (int z = 0; z < nz; z++) t.d[o + z] = Math.max(t.d[o + z], s + z * vz); } }
        t.flou(.12 * petit / pas);
        Grille o = new Grille(nx, ny, nz); for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) o.d[o.i(x, y, z)] = (float) norme(x * pas + dec[0], y * pas + dec[1], z * pas + dec[2], c, r);
        Grille ox = o.pente(0), oy = o.pente(1), oz = o.pente(2); Grille h = new Grille(nx, ny, nz); for (int i = 0; i < N; i++) { double l = Math.sqrt(ox.d[i] * (double) ox.d[i] + oy.d[i] * oy.d[i] + oz.d[i] * oz.d[i]) / pas; h.d[i] = (float) ((1 - SUIVI) * (o.d[i] - 1) / Math.max(l, 1e-3) + SUIVI * (d.d[i] + t.d[i]) / 2); }
        h.flou(.06 * petit / pas); double dehors = -1e9; for (double[] q : coins) dehors = Math.max(dehors, h.lire((q[0] - dec[0]) / pas, (q[1] - dec[1]) / pas, (q[2] - dec[2]) / pas));
        for (int i = 0; i < N; i++) h.d[i] = (float) ((h.d[i] - dehors - .6) / pas);           // aucun coin de bloc à moins de 0,6 bloc
        return new Enveloppe(h).decouper(pas, dec);
    }
    private static long cle(int x, int y, int z) { return (x & 0x1FFFFFL) << 42 | (y & 0x1FFFFFL) << 21 | z & 0x1FFFFFL; }
    private static double norme(double x, double y, double z, double[] c, double[] r) { return Math.pow(Math.pow(Math.abs(x - c[0]) / r[0], 2.25) + Math.pow(Math.abs(y - c[1]) / r[1], 2.25) + Math.pow(Math.abs(z - c[2]) / r[2], 2.25), 1 / 2.25); }

    /** Ramène p (3 nombres) sur la surface et écrit la normale dans n. */
    private void poser(double[] p, double[] n, int fois) {
        for (int k = 0; ; k++) { n[0] = gx.lire(p[0], p[1], p[2]); n[1] = gy.lire(p[0], p[1], p[2]); n[2] = gz.lire(p[0], p[1], p[2]); double l = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]) + 1e-9;
            if (k == fois) { for (int i = 0; i < 3; i++) n[i] /= l; return; } double v = f.lire(p[0], p[1], p[2]) / (l * l); for (int i = 0; i < 3; i++) p[i] -= n[i] * v; }
    }
    private static double[] milieu(double[] a, double[] b) { return new double[]{(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2}; }
    private static double[] croix(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static double[] moins(double[] a, double[] b) { return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    private static double sca(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    private Bulle decouper(double pas, double[] dec) {
        int nx = f.nx, ny = f.ny, nz = f.nz; int[] idx = new int[nx * ny * nz]; Arrays.fill(idx, -1); List<double[]> som = new ArrayList<>(); double[] v = new double[8];
        for (int x = 0; x < nx - 1; x++) for (int y = 0; y < ny - 1; y++) for (int z = 0; z < nz - 1; z++) { int k8 = 0; for (int k = 0; k < 8; k++) if ((v[k] = f.d[f.i(x + (k >> 2), y + (k >> 1 & 1), z + (k & 1))]) < 0) k8++; if (k8 == 0 || k8 == 8) continue;
            double[] m = new double[3]; int c = 0; for (int i = 0; i < 8; i++) for (int b = 1; b < 8; b <<= 1) { int j = i | b; if (j == i || v[i] < 0 == v[j] < 0) continue; double u = v[i] / (v[i] - v[j]); m[0] += (i >> 2) + (b == 4 ? u : 0); m[1] += (i >> 1 & 1) + (b == 2 ? u : 0); m[2] += (i & 1) + (b == 1 ? u : 0); c++; }
            idx[f.i(x, y, z)] = som.size(); som.add(new double[]{x + m[0] / c, y + m[1] / c, z + m[2] / c}); }
        List<double[][]> tri = new ArrayList<>(); int[] sauts = {ny * nz, nz, 1};
        for (int a = 0; a < 3; a++) { int U = sauts[(a + 1) % 3], W = sauts[(a + 2) % 3], A = sauts[a]; for (int x = 1; x < nx - 1; x++) for (int y = 1; y < ny - 1; y++) for (int z = 1; z < nz - 1; z++) { int p = f.i(x, y, z); if (f.d[p] < 0 == f.d[p + A] < 0) continue;
            double[] q0 = som.get(idx[p]), q1 = som.get(idx[p - U]), q2 = som.get(idx[p - U - W]), q3 = som.get(idx[p - W]); tri.add(new double[][]{q0, q1, q2}); tri.add(new double[][]{q0, q2, q3}); } }
        // plaques : centres bien répartis sur la surface (Lloyd)
        double[] cumul = new double[tri.size()]; double aire = 0; for (int i = 0; i < cumul.length; i++) { double[][] q = tri.get(i); double[] w = croix(moins(q[1], q[0]), moins(q[2], q[0])); cumul[i] = aire += Math.sqrt(sca(w, w)) / 2; }
        double taille = Math.max(PLAQUE, Math.sqrt(aire * pas * pas / (.866 * PLAQUES_MAX))); int N = Math.max(12, (int) (aire * pas * pas / (taille * taille * .866))); SplittableRandom al = new SplittableRandom(3); double[][] ech = new double[N * 26][], cen = new double[N][], ncen = new double[N][3];
        for (int i = 0; i < ech.length; i++) { int k = Arrays.binarySearch(cumul, al.nextDouble() * aire); double[][] q = tri.get(Math.min(k < 0 ? -k - 1 : k, cumul.length - 1)); double u = Math.sqrt(al.nextDouble()), w = al.nextDouble(); double[] p = new double[3]; for (int j = 0; j < 3; j++) p[j] = q[0][j] * (1 - u) + q[1][j] * u * (1 - w) + q[2][j] * u * w; ech[i] = p; }
        for (int i = 0; i < N; i++) cen[i] = ech[i * 26].clone();
        double maille = taille / pas; for (int tour = 0; tour < 70; tour++) { Voisins vo = new Voisins(cen, maille, nx, ny, nz); double[][] s = new double[N][4]; for (double[] p : ech) { double[] q = s[vo.proche(p)]; q[0] += p[0]; q[1] += p[1]; q[2] += p[2]; q[3]++; } for (int i = 0; i < N; i++) { if (s[i][3] > 0) for (int j = 0; j < 3; j++) cen[i][j] = s[i][j] / s[i][3]; poser(cen[i], ncen[i], 1); } }
        for (int i = 0; i < N; i++) poser(cen[i], ncen[i], 3);
        // coins des plaques : là où trois se rencontrent (triangles coupés en 16)
        Voisins vo = new Voisins(cen, maille, nx, ny, nz); Map<Long, double[]> co = new HashMap<>(); for (double[][] q : tri) { int l0 = vo.proche(q[0]), l1 = vo.proche(q[1]), l2 = vo.proche(q[2]); if (l0 == l1 && l1 == l2) continue; coins(q, 2, vo, co); }
        List<List<double[]>> par = new ArrayList<>(); for (int i = 0; i < N; i++) par.add(new ArrayList<>()); List<Long> cles = new ArrayList<>(co.keySet()); Collections.sort(cles); for (long k : cles) { double[] s = co.get(k); double[] p = {s[0] / s[3], s[1] / s[3], s[2] / s[3]}; par.get((int) (k >> 40)).add(p); par.get((int) (k >> 20 & 0xFFFFF)).add(p); par.get((int) (k & 0xFFFFF)).add(p); }
        int triangles = 0; for (var p : par) if (p.size() >= 3) triangles += p.size() * 4; float[] out = new float[triangles * 3 * NOMBRES], min = {1e9F, 1e9F, 1e9F}, max = {-1e9F, -1e9F, -1e9F}; int o = 0, plaques = 0;
        for (int i = 0; i < N; i++) { List<double[]> ps = par.get(i); if (ps.size() < 3) continue; plaques++; double[] c = cen[i], n = ncen[i], T = croix(n, Math.abs(n[1]) < .9 ? new double[]{0, 1, 0} : new double[]{1, 0, 0}), B = croix(n, T); float hasard = (float) al.nextDouble();
            ps.sort(Comparator.comparingDouble(p -> { double[] w = moins(p, c); return Math.atan2(sca(w, B) , sca(w, T)); }));
            for (int k = 0; k < ps.size(); k++) { double[] a = ps.get(k), b = ps.get((k + 1) % ps.size()), m = milieu(a, b), ma = milieu(c, a), mb = milieu(c, b); double[][] q = {c, ma, mb, ma, a, m, ma, m, mb, mb, m, b}; float[] bord = {1, .5F, .5F, .5F, 0, 0, .5F, 0, .5F, .5F, 0, 0};
                for (int j = 0; j < 12; j++) { double[] p = q[j].clone(), np = new double[3]; poser(p, np, 2); for (int x = 0; x < 3; x++) { out[o + x] = (float) (p[x] * pas + dec[x]); out[o + 3 + x] = (float) np[x]; out[o + 6 + x] = (float) (c[x] * pas + dec[x]); out[o + 9 + x] = (float) n[x]; min[x] = Math.min(min[x], out[o + x]); max[x] = Math.max(max[x], out[o + x]); } out[o + 12] = bord[j]; out[o + 13] = hasard; o += NOMBRES; } } }
        return new Bulle(out, min, max, plaques);
    }
    private static void coins(double[][] q, int reste, Voisins vo, Map<Long, double[]> co) {
        if (reste > 0) { double[] a = milieu(q[0], q[1]), b = milieu(q[1], q[2]), c = milieu(q[2], q[0]); coins(new double[][]{q[0], a, c}, reste - 1, vo, co); coins(new double[][]{a, q[1], b}, reste - 1, vo, co); coins(new double[][]{c, b, q[2]}, reste - 1, vo, co); coins(new double[][]{a, b, c}, reste - 1, vo, co); return; }
        int[] l = {vo.proche(q[0]), vo.proche(q[1]), vo.proche(q[2])}; if (l[0] == l[1] || l[1] == l[2] || l[0] == l[2]) return; Arrays.sort(l); double[] s = co.computeIfAbsent((long) l[0] << 40 | (long) l[1] << 20 | l[2], k -> new double[4]); for (int j = 0; j < 3; j++) s[j] += (q[0][j] + q[1][j] + q[2][j]) / 3; s[3]++;
    }

    /** Centre le plus proche, par casiers. */
    private static final class Voisins {
        private final double[][] c; private final double m; private final int nx, ny, nz; private final int[] tete, suite;
        Voisins(double[][] c, double m, int x, int y, int z) { this.c = c; this.m = m; nx = (int) (x / m) + 1; ny = (int) (y / m) + 1; nz = (int) (z / m) + 1; tete = new int[nx * ny * nz]; Arrays.fill(tete, -1); suite = new int[c.length]; for (int i = 0; i < c.length; i++) { int k = (casier(c[i][0], nx) * ny + casier(c[i][1], ny)) * nz + casier(c[i][2], nz); suite[i] = tete[k]; tete[k] = i; } }
        private int casier(double v, int n) { return Math.clamp((int) (v / m), 0, n - 1); }
        int proche(double[] p) {
            int x = casier(p[0], nx), y = casier(p[1], ny), z = casier(p[2], nz), b = -1; double best = 1e30;
            for (int r = 1; ; r++) { int fond = r == 1 ? 0 : r; for (int i = Math.max(0, x - r); i <= Math.min(nx - 1, x + r); i++) for (int j = Math.max(0, y - r); j <= Math.min(ny - 1, y + r); j++) for (int k = Math.max(0, z - r); k <= Math.min(nz - 1, z + r); k++) { if (Math.max(Math.abs(i - x), Math.max(Math.abs(j - y), Math.abs(k - z))) < fond) continue;
                for (int q = tete[(i * ny + j) * nz + k]; q >= 0; q = suite[q]) { double u = c[q][0] - p[0], v = c[q][1] - p[1], w = c[q][2] - p[2], d = u * u + v * v + w * w; if (d < best) { best = d; b = q; } } }
                if (b >= 0 && best <= r * m * r * m || r > nx + ny + nz) return b; }
        }
    }
}
