package fr.scaddons.upscaler;

import java.util.Arrays;

/** Les images les plus lentes et ce qui limite le jeu. Calcul pur : aucune question posée à la carte graphique. */
final class Rythme {
    enum Limite { MESURE, CARTE, CARTE_TAILLE, CARTE_FIXE, PROCESSEUR, LES_DEUX, PLAFOND }

    private static final long S = 1_000_000_000L, RECUL = 10 * S;
    private final long[] durees = new long[4096];
    private final long[] tri = new long[durees.length];
    private int suivante, nombre, lent;
    private long derniere, calcul, attendu, total;
    private double part = -1;

    void oublier() {
        suivante = nombre = lent = 0;
        derniere = calcul = attendu = total = 0;
        part = -1;
    }

    /** La mesure s'interrompt (menu, fenêtre réduite) : la prochaine durée ne compte pas. */
    void pause() {
        derniere = 0;
    }

    /** Une image réelle vient d'être faite. */
    void image(long t) {
        if (derniere != 0 && t > derniere) {
            durees[suivante] = t - derniere;
            suivante = (suivante + 1) % durees.length;
            nombre = Math.min(nombre + 1, durees.length);
        }
        derniere = t;
    }

    /**
     * Le jeu attend lui-même la fin de l'image précédente avant de continuer. Longue attente : la carte est en retard.
     * Aucune attente : elle a déjà fini, c'est le processeur qui donne le rythme.
     */
    void attente(long attente, long image) {
        attendu += attente;
        total += image;
        if (total >= S) {
            double p = (double) attendu / total;
            part = part < 0 ? p : (part + p) / 2;
            attendu = total = 0;
        }
    }

    /** Images par seconde du 1 % le plus lent des dix dernières secondes, 0 tant qu'il n'y a pas 100 images. */
    int lent(long t) {
        if (t - calcul < S / 2 && calcul != 0) return lent;
        calcul = t;
        int n = 0;
        for (long somme = 0; n < nombre && somme < RECUL; n++) somme += tri[n] = durees[(suivante - 1 - n + durees.length) % durees.length];
        if (n < 100) return lent = 0;
        Arrays.sort(tri, 0, n);
        int k = (n + 99) / 100;
        long somme = 0;
        for (int i = n - k; i < n; i++) somme += tri[i];
        return lent = (int) Math.round(k * (double) S / somme);
    }

    /** Une carte en retard ne suffit pas pour promettre un gain : il faut l'avoir constaté. */
    Limite limite(int fps, int plafond, Comparaison.Verdict taille) {
        if (plafond > 0 && fps >= plafond * 0.95) return Limite.PLAFOND;
        if (part < 0) return Limite.MESURE;
        if (part >= 0.10) return switch (taille) {
            case AIDE -> Limite.CARTE_TAILLE;
            case INUTILE -> Limite.CARTE_FIXE;
            case INCONNU -> Limite.CARTE;
        };
        return part <= 0.03 ? Limite.PROCESSEUR : Limite.LES_DEUX;
    }
}
