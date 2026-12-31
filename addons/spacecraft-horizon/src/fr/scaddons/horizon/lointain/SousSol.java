package fr.scaddons.horizon.lointain;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;

/**
 * Retire d'une case lointaine ce que personne ne voit de dehors : grottes, minerais, coffres enterrés. Le joueur reçoit moins de
 * données et rien à y lire. Les vides visibles (sous un arbre, un pont, une arche) restent : reliés à l'air libre par leur forme.
 * La lumière du ciel ne suffit pas pour en juger : Distant Horizons donne parfois 0 dehors, et chaque arbre devenait un pilier.
 * Une colonne va de haut en bas ; un point = numéro du bloc, bas et hauteur en blocs, lumières (format de Distant Horizons).
 */
public final class SousSol {
    public static final byte OPAQUE = 0, TRANSPARENT = 1, PRECIEUX = 2;
    private static final int COTE = 64, MARGE = 3, GRAND_VIDE = 16, VIDE_EN_L_AIR = 40, PORTEE = 8, PASSAGE = 2;

    private SousSol() { }

    static int numero(long p) { return (int) (p & 0x7FFFFFFFL); }
    static int hauteur(long p) { return (int) (p >>> 32 & 0xFFF); }
    static int bas(long p) { return (int) (p >>> 44 & 0xFFF); }
    static int ciel(long p) { return (int) (p >>> 56 & 0xF); }
    static long point(int numero, int bas, int hauteur) { return numero | (long) hauteur << 32 | (long) bas << 44; }

    /** @param genres par numéro de bloc ; @param mer hauteur de la mer depuis le bas du monde ; @param espace pas de sol ni de grottes, tout vide compte. Modifie les colonnes données. @return les colonnes où passe un tunnel gardé, {@code null} = aucune */
    public static boolean[] retirer(LongArrayList[] colonnes, byte[] genres, int mer, boolean espace) {
        boolean[][] vus = new boolean[colonnes.length][];
        int[] file = new int[1024]; int fin = 0;
        for (int c = 0; c < colonnes.length; c++) {
            LongArrayList col = colonnes[c]; boolean[] v = vus[c] = new boolean[col.size()];
            for (int i = 0; i < v.length; i++) {
                long p = col.getLong(i);
                if (genres[numero(p)] != TRANSPARENT) continue;
                v[i] = espace || i == 0 || v[i - 1] || ciel(p) > 0 || hauteur(p) >= VIDE_EN_L_AIR && bas(p) > mer;
                if (!espace && v[i] && hauteur(p) >= GRAND_VIDE) { if (fin == file.length) file = Arrays.copyOf(file, fin * 2); file[fin++] = c << 12 | i; }
            }
        }
        if (!espace) deProche(colonnes, vus, genres);
        // Le dessous sombre d'une grande plateforme : on le rejoint depuis le dehors, par de grands vides seulement.
        while (fin > 0) {
            int e = file[--fin], c = e >> 12; long p = colonnes[c].getLong(e & 0xFFF); int x = c / COTE, z = c % COTE;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= COTE || nz >= COTE) continue;
                int n = nx * COTE + nz; LongArrayList col = colonnes[n];
                for (int i = 0; i < vus[n].length; i++) {
                    long q = col.getLong(i);
                    if (vus[n][i] || genres[numero(q)] != TRANSPARENT) continue;
                    int commun = Math.min(bas(p) + hauteur(p), bas(q) + hauteur(q)) - Math.max(bas(p), bas(q));
                    if (commun < GRAND_VIDE) continue;
                    vus[n][i] = true; if (fin == file.length) file = Arrays.copyOf(file, fin * 2); file[fin++] = n << 12 | i;
                }
            }
        }
        boolean[] tunnels = espace ? null : traverser(colonnes, vus, genres, mer);
        int[] fond = new int[colonnes.length];
        for (int c = 0; c < fond.length; c++) {
            fond[c] = Integer.MAX_VALUE;
            for (int i = 0; i < vus[c].length; i++) if (vus[c][i]) fond[c] = Math.min(fond[c], bas(colonnes[c].getLong(i)));
        }
        // Calculé pour toutes les colonnes avant d'en changer une : chacune regarde ses voisines.
        LongArrayList[] neuves = new LongArrayList[colonnes.length];
        for (int c = 0; c < fond.length; c++) if (fond[c] != Integer.MAX_VALUE) neuves[c] = reboucher(colonnes, vus, fond, genres, c, espace);
        for (int c = 0; c < fond.length; c++) if (neuves[c] != null) { colonnes[c].clear(); colonnes[c].addAll(neuves[c]); }
        return tunnels;
    }

    /** Garde les vides reliés à l'air du dessus en {@link #PORTEE} colonnes au plus, par une ouverture de n'importe quelle hauteur. */
    private static void deProche(LongArrayList[] colonnes, boolean[][] vus, byte[] genres) {
        int[] file = new int[COTE * COTE], suite = new int[COTE * COTE]; int n = 0;
        for (int c = 0; c < colonnes.length; c++) if (vus[c].length > 0 && vus[c][0]) file[n++] = c << 12;
        boolean[][] dehors = new boolean[colonnes.length][];
        for (int c = 0; c < colonnes.length; c++) { dehors[c] = new boolean[vus[c].length]; if (vus[c].length > 0) dehors[c][0] = vus[c][0]; }
        for (int pas = 0; pas < PORTEE && n > 0; pas++) {
            int m = 0;
            for (int f = 0; f < n; f++) {
                int c = file[f] >> 12, x = c / COTE, z = c % COTE; long p = colonnes[c].getLong(file[f] & 0xFFF);
                for (int k = 0; k < 4; k++) {
                    int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                    if (nx < 0 || nz < 0 || nx >= COTE || nz >= COTE) continue;
                    int v = nx * COTE + nz; LongArrayList col = colonnes[v];
                    for (int i = 1; i < dehors[v].length; i++) {
                        long q = col.getLong(i);
                        if (bas(q) + hauteur(q) <= bas(p)) break;
                        if (dehors[v][i] || genres[numero(q)] != TRANSPARENT || bas(q) >= bas(p) + hauteur(p)) continue;
                        dehors[v][i] = vus[v][i] = true;
                        if (m == suite.length) suite = Arrays.copyOf(suite, m * 2);
                        suite[m++] = v << 12 | i;
                    }
                }
            }
            int[] t = file; file = suite; suite = t; n = m;
        }
        // L'ouverture est peut-être dans la case voisine : près du bord, un vide pas plus bas que le sol d'à côté compte aussi.
        int[] sol = new int[colonnes.length];
        for (int c = 0; c < sol.length; c++) {
            sol[c] = Integer.MAX_VALUE;
            for (int i = 0; i < dehors[c].length; i++) if (dehors[c][i]) sol[c] = bas(colonnes[c].getLong(i));
        }
        for (int c = 0; c < sol.length; c++) {
            int x = c / COTE, z = c % COTE;
            if (Math.min(Math.min(x, z), COTE - 1 - Math.max(x, z)) >= PORTEE) continue;
            int plancher = Integer.MAX_VALUE;
            for (int i = 1; i < vus[c].length; i++) {
                long q = colonnes[c].getLong(i);
                if (vus[c][i] || genres[numero(q)] != TRANSPARENT) continue;
                if (plancher == Integer.MAX_VALUE) for (int a = Math.max(0, x - PORTEE); a <= Math.min(COTE - 1, x + PORTEE); a++) for (int b = Math.max(0, z - PORTEE); b <= Math.min(COTE - 1, z + PORTEE); b++) plancher = Math.min(plancher, sol[a * COTE + b]);
                if (bas(q) >= plancher - MARGE) vus[c][i] = true;
            }
        }
    }

    /**
     * Un tunnel qui traverse une montagne se voit de dehors, aussi long soit-il : garde un vide au-dessus de la mer qui débouche à
     * deux endroits éloignés, sur un vide visible ou sur la case voisine. Une grotte à une seule entrée reste rebouchée.
     */
    private static boolean[] traverser(LongArrayList[] colonnes, boolean[][] vus, byte[] genres, int mer) {
        boolean[][] faits = new boolean[colonnes.length][];
        for (int c = 0; c < colonnes.length; c++) faits[c] = new boolean[vus[c].length];
        int[] groupe = new int[256]; boolean[] tunnels = null;
        for (int depart = 0; depart < colonnes.length; depart++) for (int d = 1; d < vus[depart].length; d++) {
            if (!cache(colonnes[depart].getLong(d), genres, mer) || vus[depart][d] || faits[depart][d]) continue;
            int n = 0, lus = 0; faits[depart][d] = true; groupe[n++] = depart << 12 | d;
            int x0 = COTE, x1 = -1, z0 = COTE, z1 = -1, sx0 = COTE, sx1 = -1, sz0 = COTE, sz1 = -1;
            while (lus < n) {
                int e = groupe[lus++], c = e >> 12, x = c / COTE, z = c % COTE; long p = colonnes[c].getLong(e & 0xFFF);
                boolean sortie = x == 0 || z == 0 || x == COTE - 1 || z == COTE - 1;
                for (int k = 0; k < 4; k++) {
                    int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                    if (nx < 0 || nz < 0 || nx >= COTE || nz >= COTE) continue;
                    int v = nx * COTE + nz; LongArrayList col = colonnes[v];
                    for (int i = 0; i < vus[v].length; i++) {
                        long q = col.getLong(i);
                        if (genres[numero(q)] != TRANSPARENT || Math.min(bas(p) + hauteur(p), bas(q) + hauteur(q)) - Math.max(bas(p), bas(q)) < PASSAGE) continue;
                        if (vus[v][i]) { sortie = true; continue; }
                        if (faits[v][i] || !cache(q, genres, mer)) continue;
                        faits[v][i] = true;
                        if (n == groupe.length) groupe = Arrays.copyOf(groupe, n * 2);
                        groupe[n++] = v << 12 | i;
                    }
                }
                x0 = Math.min(x0, x); x1 = Math.max(x1, x); z0 = Math.min(z0, z); z1 = Math.max(z1, z);
                if (sortie) { sx0 = Math.min(sx0, x); sx1 = Math.max(sx1, x); sz0 = Math.min(sz0, z); sz1 = Math.max(sz1, z); }
            }
            if (Math.max(sx1 - sx0, sz1 - sz0) * 2 < Math.max(x1 - x0, z1 - z0) || sx1 < 0) continue;
            if (tunnels == null) tunnels = new boolean[colonnes.length];
            for (int g = 0; g < n; g++) vus[groupe[g] >> 12][groupe[g] & 0xFFF] = tunnels[groupe[g] >> 12] = true;
        }
        return tunnels;
    }

    private static boolean cache(long p, byte[] genres, int mer) {
        return genres[numero(p)] == TRANSPARENT && bas(p) >= mer && hauteur(p) >= PASSAGE;
    }

    private static LongArrayList reboucher(LongArrayList[] colonnes, boolean[][] vus, int[] fond, byte[] genres, int c, boolean espace) {
        LongArrayList col = colonnes[c]; int masse = masse(col, genres), x = c / COTE, z = c % COTE;
        // Une colonne faite seulement de minerai prend la roche d'à côté.
        for (int k = 0; espace && masse < 0 && k < 4; k++) {
            int a = x + (k == 0 ? 1 : k == 1 ? -1 : 0), b = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
            if (a >= 0 && b >= 0 && a < COTE && b < COTE) masse = masse(colonnes[a * COTE + b], genres);
        }
        if (masse < 0) return null;
        // La case voisine n'est pas là pour juger : au bord, on garde jusqu'un peu sous le sol des colonnes connues.
        boolean bord = x == 0 || z == 0 || x == COTE - 1 || z == COTE - 1; int limite = Integer.MAX_VALUE;
        if (bord) {
            for (int a = Math.max(0, x - 1); a <= Math.min(COTE - 1, x + 1); a++) for (int b = Math.max(0, z - 1); b <= Math.min(COTE - 1, z + 1); b++) limite = Math.min(limite, fond[a * COTE + b]);
            limite -= MARGE;
        }
        LongArrayList neuve = new LongArrayList(col.size());
        for (int i = 0; i < col.size(); i++) {
            long p = col.getLong(i); boolean plein = genres[numero(p)] != TRANSPARENT;
            boolean garde = vus[c][i] || plein && (i > 0 && vus[c][i - 1] || i + 1 < col.size() && vus[c][i + 1]
                || bord && !espace && genres[numero(p)] == OPAQUE && bas(p) + hauteur(p) > limite
                || x > 0 && touche(colonnes[c - COTE], vus[c - COTE], p) || x < COTE - 1 && touche(colonnes[c + COTE], vus[c + COTE], p)
                || z > 0 && touche(colonnes[c - 1], vus[c - 1], p) || z < COTE - 1 && touche(colonnes[c + 1], vus[c + 1], p));
            // Un astéroïde vu de loin ne montre jamais ses filons, même à l'air libre : la roche prend la place, avec la même lumière.
            if (garde && espace && genres[numero(p)] == PRECIEUX) p = p & ~0x7FFFFFFFL | masse;
            if (garde) { neuve.add(p); continue; }
            int d = neuve.size() - 1; long q = d < 0 ? 0 : neuve.getLong(d);
            if (d >= 0 && numero(q) == masse && bas(q) == bas(p) + hauteur(p)) neuve.set(d, point(masse, bas(p), hauteur(q) + hauteur(p)) | q & 0xFF00000000000000L);
            else neuve.add(point(masse, bas(p), hauteur(p)));
        }
        return neuve;
    }

    /** Ce bloc touche-t-il, par le côté, un vide visible de la colonne voisine ? */
    private static boolean touche(LongArrayList voisine, boolean[] vus, long p) {
        for (int i = 0; i < vus.length; i++) {
            if (!vus[i]) continue;
            long q = voisine.getLong(i);
            if (bas(q) < bas(p) + hauteur(p) && bas(p) < bas(q) + hauteur(q)) return true;
        }
        return false;
    }

    /** Le bloc plein le plus présent de la colonne : la roche. */
    private static int masse(LongArrayList col, byte[] genres) {
        int meilleur = -1, record = 0;
        for (int i = 0; i < col.size(); i++) {
            int id = numero(col.getLong(i)), somme = 0;
            if (genres[id] != OPAQUE || id == meilleur) continue;
            for (int j = i; j < col.size(); j++) if (numero(col.getLong(j)) == id) somme += hauteur(col.getLong(j));
            if (somme > record) { record = somme; meilleur = id; }
        }
        return meilleur;
    }
}
