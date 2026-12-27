package fr.scaddons.utilities;

/** Voix de mégaphone : on ne garde que le milieu de la voix et on la fait saturer. 48 kHz, un canal. Garde sa mémoire d'une trame à l'autre. */
public final class Megaphone {
    /** Bas, haut (Hz), poussée et volume de sortie par effet : 1 légère, 2 mégaphone. */
    private static final double[][] REGLAGES = {null, {220, 5200, 1.6, .85}, {480, 3000, 5, .62}};
    private final double[][] b = new double[4][5], z = new double[4][2]; private int effet = -1;
    /** Second ordre, Butterworth. */
    private static void filtre(double[] c, double f, boolean haut) {
        double w = 2 * Math.PI * f / 48000, k = Math.cos(w), a = Math.sin(w) / Math.sqrt(2), n = 1 + a; double x = haut ? (1 + k) / 2 : (1 - k) / 2;
        c[0] = x / n; c[1] = (haut ? -2 : 2) * x / n; c[2] = x / n; c[3] = -2 * k / n; c[4] = (1 - a) / n;
    }
    public void oublier() { for (double[] m : z) m[0] = m[1] = 0; }
    public short[] passer(short[] s, int e) {
        if (e <= 0) return s; e = Math.min(e, 2); double[] r = REGLAGES[e]; if (e != effet) { effet = e; oublier(); filtre(b[0], r[0], true); filtre(b[1], r[0], true); filtre(b[2], r[1], false); filtre(b[3], r[1], false); }
        short[] o = new short[s.length];
        for (int i = 0; i < s.length; i++) {
            double x = s[i] / 32768.0; for (int k = 0; k < 4; k++) { if (k == 2) x = Math.tanh(x * r[2]); double[] c = b[k], m = z[k]; double y = c[0] * x + m[0]; m[0] = c[1] * x - c[3] * y + m[1]; m[1] = c[2] * x - c[4] * y; x = y; }
            o[i] = (short) Math.clamp(Math.round(x * r[3] * 32767), -32768, 32767);
        }
        return o;
    }
    /** Force d'une trame, 0 à 1, pour l'écran. */
    public static float force(short[] s) { double t = 0; for (short v : s) t += (double) v * v; return s.length == 0 ? 0 : (float) Math.min(1, Math.sqrt(t / s.length) / 6500); }
}
