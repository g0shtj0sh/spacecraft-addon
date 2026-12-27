package fr.scaddons.utilities.client;

import java.util.Arrays;

/** Grille 3D de nombres et les quelques calculs dont l'enveloppe du bouclier et le champ de force ont besoin. Aucun lien avec Minecraft. */
public final class Grille {
    public final int nx, ny, nz; public final float[] d;
    public Grille(int nx, int ny, int nz) { this.nx = nx; this.ny = ny; this.nz = nz; d = new float[Math.multiplyExact(Math.multiplyExact(nx, ny), nz)]; }
    public int i(int x, int y, int z) { return (x * ny + y) * nz + z; }

    /** Distance (en cases) de chaque case à la case vraie la plus proche. */
    public static Grille distance(int nx, int ny, int nz, boolean[] vrai) {
        Grille g = new Grille(nx, ny, nz); for (int i = 0; i < g.d.length; i++) g.d[i] = vrai[i] ? 0 : 1e12F;
        int m = Math.max(nx, Math.max(ny, nz)); double[] a = new double[m], w = new double[m + 1]; int[] v = new int[m];
        for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) g.ligne(g.i(x, y, 0), 1, nz, a, w, v);
        for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) g.ligne(g.i(x, 0, z), nz, ny, a, w, v);
        for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) g.ligne(g.i(0, y, z), ny * nz, nx, a, w, v);
        for (int i = 0; i < g.d.length; i++) g.d[i] = (float) Math.sqrt(g.d[i]); return g;
    }
    private void ligne(int o, int pas, int l, double[] g, double[] w, int[] v) {
        for (int q = 0; q < l; q++) g[q] = d[o + q * pas]; int k = 0; v[0] = 0; w[0] = -1e30; w[1] = 1e30;
        for (int q = 1; q < l; q++) { double s = inter(g, q, v[k]); while (s <= w[k]) s = inter(g, q, v[--k]); v[++k] = q; w[k] = s; w[k + 1] = 1e30; }
        k = 0; for (int q = 0; q < l; q++) { while (w[k + 1] < q) k++; int e = q - v[k]; d[o + q * pas] = (float) (e * (double) e + g[v[k]]); }
    }
    private static double inter(double[] g, int q, int p) { return (g[q] + (double) q * q - g[p] - (double) p * p) / (2.0 * (q - p)); }

    /** Flou gaussien, bords en miroir. */
    public Grille flou(double sigma) {
        int r = (int) (4 * sigma + .5); if (r < 1) return this; float[] k = new float[r + 1]; double t = 0; for (int i = 0; i <= r; i++) { double e = Math.exp(-.5 * i * i / (sigma * sigma)); k[i] = (float) e; t += i == 0 ? e : 2 * e; } for (int i = 0; i <= r; i++) k[i] /= (float) t;
        float[] l = new float[Math.max(nx, Math.max(ny, nz))];
        for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) flou(i(x, y, 0), 1, nz, k, l); for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) flou(i(x, 0, z), nz, ny, k, l); for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) flou(i(0, y, z), ny * nz, nx, k, l);
        return this;
    }
    private void flou(int o, int pas, int n, float[] k, float[] l) {
        for (int q = 0; q < n; q++) l[q] = d[o + q * pas];
        for (int q = 0; q < n; q++) { float s = l[q] * k[0]; for (int e = 1; e < k.length; e++) s += (l[miroir(q - e, n)] + l[miroir(q + e, n)]) * k[e]; d[o + q * pas] = s; }
    }
    private static int miroir(int q, int n) { int p = 2 * n; q = Math.floorMod(q, p); return q < n ? q : p - 1 - q; }

    /** Valeur entre les cases, coordonnées ramenées dans la grille. */
    public float lire(double x, double y, double z) {
        x = Math.clamp(x, 0, nx - 1.0001); y = Math.clamp(y, 0, ny - 1.0001); z = Math.clamp(z, 0, nz - 1.0001); int i = (int) x, j = (int) y, k = (int) z, a = i(i, j, k), Y = nz, X = ny * nz; float u = (float) x - i, v = (float) y - j, w = (float) z - k;
        float c00 = d[a] + (d[a + 1] - d[a]) * w, c01 = d[a + Y] + (d[a + Y + 1] - d[a + Y]) * w, c10 = d[a + X] + (d[a + X + 1] - d[a + X]) * w, c11 = d[a + X + Y] + (d[a + X + Y + 1] - d[a + X + Y]) * w;
        float c0 = c00 + (c01 - c00) * v, c1 = c10 + (c11 - c10) * v; return c0 + (c1 - c0) * u;
    }
    /** Pente selon un axe (0 x, 1 y, 2 z), par case. */
    public Grille pente(int axe) {
        Grille g = new Grille(nx, ny, nz); int p = axe == 0 ? ny * nz : axe == 1 ? nz : 1, n = axe == 0 ? nx : axe == 1 ? ny : nz;
        for (int i = 0; i < d.length; i++) { int q = i / p % n; g.d[i] = q == 0 ? d[i + p] - d[i] : q == n - 1 ? d[i] - d[i - p] : (d[i + p] - d[i - p]) / 2; } return g;
    }

    /** Distance signée (m, négative dedans) à un vaisseau : un point par bloc, adoucie, pour le champ de force. Origine rendue : coin de la case (0,0,0) = min - marge. */
    public static Grille volume(int nx, int ny, int nz, boolean[] plein) {
        boolean[] vide = new boolean[plein.length]; for (int i = 0; i < vide.length; i++) vide[i] = !plein[i]; Grille a = distance(nx, ny, nz, plein), b = distance(nx, ny, nz, vide), g = new Grille(nx, ny, nz);
        for (int i = 0; i < g.d.length; i++) g.d[i] = a.d[i] > 0 ? a.d[i] - .5F : .5F - b.d[i];
        for (int[] e : new int[][]{{1, nz}, {nz, ny}, {ny * nz, nx}}) { float[] s = g.d, t = Arrays.copyOf(s, s.length); for (int i = 0; i < s.length; i++) { int k = i / e[0] % e[1]; if (k > 0 && k < e[1] - 1) t[i] = .25F * s[i - e[0]] + .5F * s[i] + .25F * s[i + e[0]]; } System.arraycopy(t, 0, s, 0, s.length); }
        return g;
    }
}
