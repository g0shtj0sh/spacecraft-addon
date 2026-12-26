package fr.scaddons.creatif.client.apercu;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Allège les facettes d'un plan jusqu'à tenir sous un plafond, du moins au plus visible :
 * <ol>
 *   <li>COQUE : les facettes qu'aucune vue ne montre partent (essai sous {@code LACETS × TANGAGES} angles, ceux que la caméra permet) ;</li>
 *   <li>FORMES : les blocs les plus chargés, et eux seuls, deviennent des petits cubes d’un quart, d’un demi puis d’un bloc, à leur couleur
 *       moyenne (peinture comprise) ; on s'arrête dès que ça tient, le reste garde son modèle exact ;</li>
 *   <li>GROUPES : tout le plan en cubes de 1, 2, 4… blocs, dernier recours, qui finit toujours par tenir.</li>
 * </ol>
 * Sans dépendance au jeu, sans état partagé ; {@code arret} est relu souvent et lève {@link CancellationException}.
 */
public final class Allegement {
    public static final int COQUE = 2, FORMES = 3, GROUPES = 4;
    private static final int LACETS = 12;
    /** La caméra de l'aperçu va de −60° (dessous) à 80° (dessus). */
    private static final float[] TANGAGES = {-58, -25, 5, 30, 55, 79};
    private static final int IMAGE_MAX = 1024;

    /** Facettes gardées et palier atteint. */
    public record Resultat(Facettes facettes, int palier, String detail) {
    }

    private final int max;
    private final BooleanSupplier arret;
    private final float u, v;

    /** {@code u, v} : point blanc de la planche de textures, pour les facettes de couleur unie. */
    public Allegement(int max, float u, float v, BooleanSupplier arret) {
        this.max = max;
        this.u = u;
        this.v = v;
        this.arret = arret;
    }

    private void verifier() {
        if (arret.getAsBoolean()) throw new CancellationException();
    }

    public Resultat alleger(Facettes tout) {
        Facettes vues = garder(tout, visibles(tout));
        if (vues.n <= max) return new Resultat(vues, COQUE, vues.n + " vues sur " + tout.n);
        vues = parBloc(vues);
        for (float pas : new float[] {0.25F, 0.5F, 1}) {
            Resultat r = formes(vues, pas);
            if (r != null) return r;
        }
        Cubes cubes = new Cubes(1);
        for (int i = 0; i < vues.n; i++) cubes.ajouter(vues, i);
        return grouper(cubes);
    }

    /** Les mêmes facettes rangées par bloc : celui où tombe leur centre, un peu en dessous de la surface. */
    private static Facettes parBloc(Facettes f) {
        Map<Long, Integer> numeros = new HashMap<>();
        long[] ordre = new long[f.n];
        for (int i = 0; i < f.n; i++) {
            int[] c = new int[3];
            for (int a = 0; a < 3; a++) {
                int o = i * 12 + a;
                float milieu = (f.pos[o] + f.pos[o + 3] + f.pos[o + 6] + f.pos[o + 9]) / 4;
                c[a] = (int) Math.floor(milieu - 0.02F * f.normale[i * 3 + a]);
            }
            ordre[i] = (long) numeros.computeIfAbsent(Cubes.cle(c[0], c[1], c[2]), k -> numeros.size()) << 32 | i;
        }
        Arrays.sort(ordre);
        Facettes r = new Facettes();
        for (long o : ordre) {
            r.copier(f, (int) o);
            r.bloc[r.n - 1] = (int) (o >> 32);
        }
        return r;
    }

    /** Dernier palier : cubes de plus en plus gros. */
    public Resultat grouper(Cubes cubes) {
        for (Cubes c = cubes;; c = c.doubler()) {
            verifier();
            Facettes f = new Facettes();
            if (c.dessiner(f, max, null)) return new Resultat(f, GROUPES, "cubes de " + c.pas + " bloc(s)");
        }
    }

    // ---------- palier 2 : ce qui se voit ----------

    private static Facettes garder(Facettes f, boolean[] oui) {
        Facettes r = new Facettes();
        for (int i = 0; i < f.n; i++) if (oui[i]) r.copier(f, i);
        return r;
    }

    /**
     * Facettes vues d'au moins un angle. Pour chaque angle : une image de profondeur des facettes pleines, puis neuf points par
     * facette comparés à la profondeur la plus lointaine des pixels voisins (dans le doute, la facette reste).
     */
    boolean[] visibles(Facettes f) {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, maxi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int i = 0; i < f.n * 12; i++) {
            min[i % 3] = Math.min(min[i % 3], f.pos[i]);
            maxi[i % 3] = Math.max(maxi[i % 3], f.pos[i]);
        }
        float cx = (min[0] + maxi[0]) / 2, cy = (min[1] + maxi[1]) / 2, cz = (min[2] + maxi[2]) / 2;
        float dx = maxi[0] - min[0], dy = maxi[1] - min[1], dz = maxi[2] - min[2];
        float rayon = 0.5F * (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 0.1F;
        int cote = Math.clamp((int) Math.ceil(rayon * 2 * 6), 64, IMAGE_MAX);
        float echelle = (cote - 2) / (2 * rayon);
        // Un petit détail ne cache presque rien : seules les facettes d'au moins un vingtième de bloc carré font écran.
        boolean[] ecran = new boolean[f.n], vue = new boolean[f.n];
        for (int i = 0; i < f.n; i++) ecran[i] = f.sorte[i] == Facettes.PLEINE && f.aire(i) > 0.05F;
        float[] prof = new float[cote * cote], loin = new float[cote * cote], x = new float[4], y = new float[4], z = new float[4];
        for (int t = 0; t < TANGAGES.length; t++) {
            for (int l = 0; l < LACETS; l++) {
                verifier();
                double lacet = Math.toRadians((l + (t & 1) * 0.5) * 360 / LACETS + 7), tangage = Math.toRadians(TANGAGES[t]);
                float cl = (float) Math.cos(lacet), sl = (float) Math.sin(lacet), ct = (float) Math.cos(tangage), st = (float) Math.sin(tangage);
                // (vx, vy, vz) : vers l'observateur ; (rx, rz) : droite ; (hx, hy, hz) : haut.
                float vx = sl * ct, vy = st, vz = cl * ct, rx = cl, rz = -sl, hx = -sl * st, hy = ct, hz = -cl * st;
                Arrays.fill(prof, -Float.MAX_VALUE);
                for (int i = 0; i < f.n; i++) {
                    if (!ecran[i] || f.normale[i * 3] * vx + f.normale[i * 3 + 1] * vy + f.normale[i * 3 + 2] * vz <= 0) continue;
                    for (int c = 0; c < 4; c++) {
                        int o = i * 12 + c * 3;
                        float px = f.pos[o] - cx, py = f.pos[o + 1] - cy, pz = f.pos[o + 2] - cz;
                        x[c] = (px * rx + pz * rz + rayon) * echelle + 1;
                        y[c] = (px * hx + py * hy + pz * hz + rayon) * echelle + 1;
                        z[c] = px * vx + py * vy + pz * vz;
                    }
                    triangle(prof, cote, x[0], y[0], z[0], x[1], y[1], z[1], x[2], y[2], z[2]);
                    triangle(prof, cote, x[0], y[0], z[0], x[2], y[2], z[2], x[3], y[3], z[3]);
                }
                reculer(prof, loin, cote);
                float marge = 1.5F / echelle;
                for (int i = 0; i < f.n; i++) {
                    if (vue[i] || f.normale[i * 3] * vx + f.normale[i * 3 + 1] * vy + f.normale[i * 3 + 2] * vz <= 0) continue;
                    points:
                    for (int a = 0; a < 3; a++) {
                        for (int b = 0; b < 3; b++) {
                            float s = 0.08F + a * 0.42F, q = 0.08F + b * 0.42F, px = 0, py = 0, pz = 0;
                            for (int c = 0; c < 4; c++) {
                                float w = (c == 0 || c == 3 ? 1 - s : s) * (c < 2 ? 1 - q : q);
                                int o = i * 12 + c * 3;
                                px += w * f.pos[o];
                                py += w * f.pos[o + 1];
                                pz += w * f.pos[o + 2];
                            }
                            px -= cx; py -= cy; pz -= cz;
                            int ix = (int) ((px * rx + pz * rz + rayon) * echelle + 1), iy = (int) ((px * hx + py * hy + pz * hz + rayon) * echelle + 1);
                            if (px * vx + py * vy + pz * vz + marge >= loin[iy * cote + ix]) {
                                vue[i] = true;
                                break points;
                            }
                        }
                    }
                }
            }
        }
        return vue;
    }

    private static void triangle(float[] prof, int cote, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2) {
        float d = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (Math.abs(d) < 1.0e-6F) return;
        int ax = Math.max(0, (int) Math.min(x0, Math.min(x1, x2))), bx = Math.min(cote - 1, (int) Math.max(x0, Math.max(x1, x2)) + 1);
        int ay = Math.max(0, (int) Math.min(y0, Math.min(y1, y2))), by = Math.min(cote - 1, (int) Math.max(y0, Math.max(y1, y2)) + 1);
        float gx = ((z1 - z0) * (y2 - y0) - (z2 - z0) * (y1 - y0)) / d, gy = ((x1 - x0) * (z2 - z0) - (x2 - x0) * (z1 - z0)) / d;
        float e = -1.0e-4F;
        for (int y = ay; y <= by; y++) {
            float py = y + 0.5F - y0;
            for (int x = ax; x <= bx; x++) {
                float px = x + 0.5F - x0;
                float w1 = (px * (y2 - y0) - (x2 - x0) * py) / d, w2 = ((x1 - x0) * py - px * (y1 - y0)) / d;
                if (w1 < e || w2 < e || w1 + w2 > 1 - e) continue;
                float z = z0 + gx * px + gy * py;
                int o = y * cote + x;
                if (z > prof[o]) prof[o] = z;
            }
        }
    }

    /** Profondeur la plus lointaine des 3 × 3 pixels voisins. */
    private static void reculer(float[] de, float[] vers, int cote) {
        float[] ligne = new float[cote * cote];
        for (int y = 0; y < cote; y++) {
            for (int x = 0; x < cote; x++) {
                int o = y * cote + x;
                float m = de[o];
                if (x > 0) m = Math.min(m, de[o - 1]);
                if (x < cote - 1) m = Math.min(m, de[o + 1]);
                ligne[o] = m;
            }
        }
        for (int y = 0; y < cote; y++) {
            for (int x = 0; x < cote; x++) {
                int o = y * cote + x;
                float m = ligne[o];
                if (y > 0) m = Math.min(m, ligne[o - cote]);
                if (y < cote - 1) m = Math.min(m, ligne[o + cote]);
                vers[o] = m;
            }
        }
    }

    // ---------- palier 3 : formes simplifiées ----------

    /**
     * Remplace les blocs qui rapportent le plus, jusqu'à tenir ; null si même tous remplacés ne suffisent pas. Les facettes d'un
     * bloc se suivent : un seul bloc en cubes à la fois, la mémoire reste petite.
     */
    private Resultat formes(Facettes f, float pas) {
        int blocs = 0;
        for (int i = 0; i < f.n; i++) if (i == 0 || f.bloc[i] != f.bloc[i - 1]) blocs++;
        int[] debut = new int[blocs + 1];
        long[] gains = new long[blocs];
        for (int i = 0, b = 0; i < f.n; i++) if (i == 0 || f.bloc[i] != f.bloc[i - 1]) debut[b++] = i;
        debut[blocs] = f.n;
        for (int b = 0; b < blocs; b++) {
            if ((b & 255) == 0) verifier();
            int avant = debut[b + 1] - debut[b], gain = avant <= 2 ? 0 : avant - cubes(f, debut[b], debut[b + 1], pas).compter();
            gains[b] = (long) gain << 32 | b;
        }
        Arrays.sort(gains);
        boolean[] change = new boolean[blocs];
        int total = f.n, remplaces = 0;
        for (int i = blocs - 1; i >= 0 && total > max; i--) {
            int gain = (int) (gains[i] >> 32);
            if (gain <= 0) return null;
            change[(int) gains[i]] = true;
            total -= gain;
            remplaces++;
        }
        if (total > max) return null;
        Facettes r = new Facettes();
        for (int b = 0; b < blocs; b++) {
            if (change[b]) cubes(f, debut[b], debut[b + 1], pas).dessiner(r, Integer.MAX_VALUE, f.bloc[debut[b]]);
            else for (int i = debut[b]; i < debut[b + 1]; i++) r.copier(f, i);
        }
        return new Resultat(r, FORMES, remplaces + " blocs sur " + blocs + " simplifiés au pas de " + pas);
    }

    private Cubes cubes(Facettes f, int de, int a, float pas) {
        Cubes c = new Cubes(pas);
        c.cotes = 0;
        for (int i = de; i < a; i++) {
            c.ajouter(f, i);
            for (int d = 0; d < 6; d++) {
                int[] v = Cubes.COTES[d];
                if (f.normale[i * 3] * v[0] + f.normale[i * 3 + 1] * v[1] + f.normale[i * 3 + 2] * v[2] > 0.1F) c.cotes |= 1 << d;
            }
        }
        return c;
    }

    /** Petits cubes colorés, remplis par la surface des facettes ; les faces entre deux cubes ne sont pas dessinées. */
    public final class Cubes {
        final float pas;
        /** Clé de la case -> {poids, r, v, b}. */
        private final Map<Long, float[]> cases = new HashMap<>();
        /** Côtés à dessiner, un bit par {@link #COTES} : un côté qu'aucune facette vue ne regarde est inutile. */
        private int cotes = 63;

        public Cubes(float pas) {
            this.pas = pas;
        }

        private static long cle(int x, int y, int z) {
            return (x & 0x1FFFFFL) << 42 | (y & 0x1FFFFFL) << 21 | z & 0x1FFFFFL;
        }

        private static int x(long c) { return (int) (c << 1 >> 43); }
        private static int y(long c) { return (int) (c << 22 >> 43); }
        private static int z(long c) { return (int) (c << 43 >> 43); }

        /** Étale la facette {@code i} dans les cases qu'elle traverse, vers l'intérieur de sa surface. */
        public void ajouter(Facettes f, int i) {
            int o = i * 12;
            float cote1 = longueur(f.pos, o, o + 3), cote2 = longueur(f.pos, o + 3, o + 6), cote3 = longueur(f.pos, o, o + 9);
            int na = Math.max(1, (int) Math.ceil(cote1 / pas * 2)), nb = Math.max(1, (int) Math.ceil(Math.max(cote2, cote3) / pas * 2));
            float poids = Math.max(f.aire(i), 1.0e-5F) / (na * nb);
            int m = f.moyenne[i];
            for (int a = 0; a < na; a++) {
                for (int b = 0; b < nb; b++) {
                    float s = (a + 0.5F) / na, q = (b + 0.5F) / nb, px = 0, py = 0, pz = 0;
                    for (int c = 0; c < 4; c++) {
                        float w = (c == 0 || c == 3 ? 1 - s : s) * (c < 2 ? 1 - q : q);
                        px += w * f.pos[o + c * 3];
                        py += w * f.pos[o + c * 3 + 1];
                        pz += w * f.pos[o + c * 3 + 2];
                    }
                    float e = 0.02F;
                    ajouter((int) Math.floor((px - e * f.normale[i * 3]) / pas), (int) Math.floor((py - e * f.normale[i * 3 + 1]) / pas),
                        (int) Math.floor((pz - e * f.normale[i * 3 + 2]) / pas), poids, m);
                }
            }
        }

        /** Une case, avec un poids et une couleur moyenne. */
        public void ajouter(int x, int y, int z, float poids, int rvb) {
            float[] c = cases.computeIfAbsent(cle(x, y, z), k -> new float[4]);
            c[0] += poids;
            c[1] += poids * (rvb >> 16 & 255);
            c[2] += poids * (rvb >> 8 & 255);
            c[3] += poids * (rvb & 255);
        }

        private static float longueur(float[] p, int a, int b) {
            float x = p[a] - p[b], y = p[a + 1] - p[b + 1], z = p[a + 2] - p[b + 2];
            return (float) Math.sqrt(x * x + y * y + z * z);
        }

        Cubes doubler() {
            Cubes r = new Cubes(pas * 2);
            cases.forEach((k, c) -> {
                float[] d = r.cases.computeIfAbsent(cle(x(k) >> 1, y(k) >> 1, z(k) >> 1), q -> new float[4]);
                for (int i = 0; i < 4; i++) d[i] += c[i];
            });
            return r;
        }

        static final int[][] COTES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

        int compter() {
            int n = 0;
            for (long k : cases.keySet()) for (int s = 0; s < 6; s++) if (libre(k, s)) n++;
            return n;
        }

        private boolean libre(long k, int s) {
            int[] d = COTES[s];
            return (cotes >> s & 1) != 0 && !cases.containsKey(cle(x(k) + d[0], y(k) + d[1], z(k) + d[2]));
        }

        /** Dessine les faces libres ; faux si le plafond est dépassé. */
        boolean dessiner(Facettes f, int plafond, Integer bloc) {
            float[] uvs = {u, v, u, v, u, v, u, v}, p = new float[12];
            for (Map.Entry<Long, float[]> e : cases.entrySet()) {
                long k = e.getKey();
                float[] c = e.getValue();
                int rvb = Math.round(c[1] / c[0]) << 16 | Math.round(c[2] / c[0]) << 8 | Math.round(c[3] / c[0]);
                for (int s = 0; s < 6; s++) {
                    if (!libre(k, s)) continue;
                    int[] d = COTES[s];
                    if (f.n >= plafond) return false;
                    int axe = d[0] != 0 ? 0 : d[1] != 0 ? 1 : 2, a = (axe + 1) % 3, b = (axe + 2) % 3;
                    boolean devant = d[axe] > 0;
                    float[] base = {x(k) * pas, y(k) * pas, z(k) * pas};
                    for (int i = 0; i < 4; i++) {
                        int j = devant ? i : 3 - i;
                        p[i * 3 + axe] = base[axe] + (devant ? pas : 0);
                        p[i * 3 + a] = base[a] + (j == 1 || j == 2 ? pas : 0);
                        p[i * 3 + b] = base[b] + (j >= 2 ? pas : 0);
                    }
                    f.ajouter(p, uvs, 0xFF000000 | rvb, rvb, bloc == null ? 0 : bloc, Facettes.PLEINE, d[0], d[1], d[2]);
                }
            }
            return true;
        }
    }
}
