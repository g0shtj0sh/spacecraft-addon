package fr.scaddons.utilities.client;

import java.util.Arrays;
import java.util.List;

/**
 * Voile du champ de force : une surface liquide calculée au pas fixe de 1/120 s, donc même mouvement à 30 ou à 200 images/s.
 * Chaque case garde sa distance au trou laissé par l'objet (s), la bosse du voile (h), sa vitesse (v) et si un objet la touche (tenue).
 * Copie de effets/voile.js. Au repos, plus aucun calcul.
 */
public final class Voile {
    /** Distance signée à un objet, en mètres, dans le repère du champ. */
    public interface Forme { float a(float x, float y, float z); }
    /** vitesse : à travers le plan, en m/s. */
    public record Objet(Forme forme, float vitesse) { }
    public static final int NOMBRES = 7; static final float PAS = 1 / 120F;

    final int nx, ny; private final float x0, y0, ax, ay, cap; public final float demi;
    private final float[] s, h, v, tenue; private double temps; float act, hc; boolean repos = true;

    public Voile(float x0, float y0, float x1, float y1) {
        float l = x1 - x0, t = y1 - y0; this.x0 = x0; this.y0 = y0; demi = Math.min(l, t) / 2; float dx = Math.clamp(demi / 17, .12F, .5F);
        nx = Math.max(3, Math.round(l / dx) + 1); ny = Math.max(3, Math.round(t / dx) + 1); ax = l / (nx - 1); ay = t / (ny - 1); cap = .45F * demi;
        s = new float[nx * ny]; Arrays.fill(s, cap); h = new float[nx * ny]; v = new float[nx * ny]; tenue = new float[nx * ny];
    }
    public static Forme boite(float rx, float ry, float rz) {
        float a = .12F; return (x, y, z) -> { float p = Math.abs(x) - rx + a, q = Math.abs(y) - ry + a, r = Math.abs(z) - rz + a, m = Math.max(p, 0), n = Math.max(q, 0), o = Math.max(r, 0);
            return (float) Math.sqrt(m * m + n * n + o * o) + Math.min(Math.max(p, Math.max(q, r)), 0) - a; };
    }
    private static float reste(double tau) { return (float) (1 - Math.exp(-PAS / tau)); }
    private static final float OUVRE = reste(.035), FERME = reste(.30), PREND = reste(.03), LACHE = reste(.07), SUIT = reste(.12);

    public void pas(List<Objet> objets) {
        float c = 1.55F * demi, l = .26F * demi, bosse = .075F * demi, kx = c / ax * c / ax, ky = c / ay * c / ay, vmax = 1.5F * demi * PAS, proche = 0, somme = 0; int n = 0; temps += PAS;
        int no = objets.size(); float[] sat = new float[no]; for (int o = 0; o < no; o++) sat[o] = (float) Math.tanh(objets.get(o).vitesse / (.5 * demi)) * bosse;
        for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
            int k = j * nx + i; float x = x0 + i * ax, y = y0 + j * ay, d = cap, f = 0;
            for (int o = 0; o < no; o++) { float e = objets.get(o).forme.a(x, y, h[k] * .5F); if (e >= cap) continue; d = Math.min(d, e); float r = Math.max(e, 0) / l;
                f += (float) Math.exp(-r * r) * (sat[o] + .10F * bosse * (float) Math.sin(temps * 9 - e * 5 / demi) - h[k]) * 260; }
            float g = d - s[k]; s[k] += g < 0 ? g * OUVRE : Math.min(g * FERME, vmax); boolean colle = g < .02F * demi; tenue[k] += ((colle && d < cap ? 1 : 0) - tenue[k]) * (colle ? PREND : LACHE);
            if (s[k] < l) proche = Math.max(proche, 1 - Math.max(s[k], 0) / l); if (Math.abs(s[k]) < l * .4F) { somme += h[k]; n++; }
            if (i > 0 && j > 0 && i < nx - 1 && j < ny - 1) v[k] += PAS * (kx * (h[k - 1] + h[k + 1] - 2 * h[k]) + ky * (h[k - nx] + h[k + nx] - 2 * h[k]) + f - 2.1F * v[k] - 6 * h[k]);
        }
        float m = 0; for (int k = 0; k < h.length; k++) { h[k] += v[k] * PAS; v[k] *= .9985F; m = Math.max(m, Math.max(Math.abs(h[k]), Math.abs(v[k]) * .05F)); }
        act += (proche - act) * SUIT; hc = n > 0 ? somme / n : hc * .98F; repos = m < .0005F * demi && act < .003F && no == 0;
        if (repos) { Arrays.fill(h, 0); Arrays.fill(v, 0); Arrays.fill(s, cap); Arrays.fill(tenue, 0); act = hc = 0; }
    }
    /** x, y, bosse, distance au trou, pente x, pente y, tenue ; les pentes valent 1 pour une vague franche. */
    public void sommet(int i, int j, float[] o) {
        int k = j * nx + i, a = Math.max(i - 1, 0), b = Math.min(i + 1, nx - 1), c = Math.max(j - 1, 0), d = Math.min(j + 1, ny - 1); float e = .26F / .075F;
        o[0] = x0 + i * ax; o[1] = y0 + j * ay; o[2] = h[k]; o[3] = s[k]; o[4] = (h[j * nx + b] - h[j * nx + a]) / ((b - a) * ax) * e; o[5] = (h[d * nx + i] - h[c * nx + i]) / ((d - c) * ay) * e; o[6] = tenue[k];
    }
}
