package fr.scaddons.upscaler;

/**
 * Choisit la taille de rendu pour tenir les images par seconde visées. Calcul pur, une décision par demi-seconde au plus.
 * Chaque changement redimensionne des textures (et relance celles d'Iris), donc : peu de tailles, des paliers francs, un essai jugé avant le suivant.
 */
final class Automatique {
    /** Écarts supérieurs à 1/12 : le moteur ignore les changements plus petits. Jamais 100 %, qui couperait l'agrandissement et se verrait. */
    static final float[] TAILLES = {0.87F, 0.77F, 0.667F, 0.59F, 0.5F, 0.42F};
    private static final long S = 1_000_000_000L, FENETRE = S / 2, ATTENTE_BAISSE = 30 * S, ATTENTE_HAUSSE = 15 * S, ATTENTE_MAX = 240 * S;
    private static final double BAS = 0.93, TENU = 0.97;

    private int dernier = TAILLES.length - 1, rang = 2, rangAvant, bas, tenu, large, jugees;
    private long avant, debut, repos, bloqueBas, bloqueHaut, attenteBas = ATTENTE_BAISSE, attenteHaut = ATTENTE_HAUSSE;
    private int images;
    private double fpsAvant, somme;
    private boolean essai, baisse;

    /** Garde la taille trouvée, oublie les mesures et les attentes. */
    void oublier() {
        avant = 0;
        bloqueBas = bloqueHaut = 0;
        attenteBas = ATTENTE_BAISSE;
        attenteHaut = ATTENTE_HAUSSE;
        recommencer();
    }

    private void recommencer() {
        images = bas = tenu = large = jugees = 0;
        somme = 0;
        essai = false;
    }

    /** Jamais moins de 540 lignes dessinées ; 100 % (rendu normal) si l'image est déjà trop petite pour être réduite. */
    float taille(int lignes) {
        int n = TAILLES.length - 1;
        while (n >= 0 && Math.round(lignes * TAILLES[n]) < Conseil.LIGNES_MIN) n--;
        if (n != dernier) {
            dernier = n;
            rang = Math.max(0, Math.min(rang, n));
            recommencer();
        }
        return taille();
    }

    float taille() {
        return dernier < 0 ? 1 : TAILLES[rang];
    }

    /**
     * @param vise images par seconde voulues
     * @param plafond limite du jeu ou de l'écran, 0 s'il n'y en a pas
     * @param libre faux quand la mesure ne vaut rien (menu ouvert, fenêtre réduite, joueur absent)
     */
    float image(long t, int vise, int plafond, boolean libre) {
        long dt = t - avant;
        boolean premiere = avant == 0;
        avant = t;
        if (!libre || premiere || dt <= 0 || dt > S) {   // chargement, retour de menu : trois secondes sans décision
            recommencer();
            repos = t + 3 * S;
            debut = t;
            return taille();
        }
        if (t < repos) {
            debut = t;
            return taille();
        }
        images++;
        if (t - debut >= FENETRE) {
            double fps = images * (double) S / (t - debut);
            debut = t;
            images = 0;
            decider(t, fps, plafond > 0 ? Math.min(vise, plafond) : vise, plafond > 0 && fps >= plafond * 0.95);
        }
        return taille();
    }

    private void decider(long t, double fps, double vise, boolean plafonne) {
        if (essai) {
            somme += fps;
            if (++jugees == 3) juger(t, somme / 3, vise);
        } else if (fps < vise * BAS) {
            tenu = large = 0;
            if (++bas >= 4 && t >= bloqueBas && rang < dernier) changer(t, fps, Math.min(dernier, rang + (fps < vise * 0.65 ? 2 : 1)));
        } else {
            bas = 0;
            if (fps < vise * TENU || rang == 0) {
                tenu = large = 0;
                return;
            }
            tenu++;
            // Au pire, tout le temps passé dépend du nombre de points dessinés.
            double rapport = TAILLES[rang] / TAILLES[rang - 1];
            large = fps * rapport * rapport >= vise * 1.03 ? large + 1 : 0;
            // Un jeu plafonné ne dit pas quelle marge il reste : on essaie, de moins en moins souvent si ça rate.
            if (t >= bloqueHaut && (large >= 10 || plafonne && tenu >= 30)) changer(t, fps, rang - 1);
        }
    }

    private void changer(long t, double fps, int nouveau) {
        baisse = nouveau > rang;
        rangAvant = rang;
        rang = nouveau;
        fpsAvant = fps;
        recommencer();
        essai = true;
        repos = t + S;   // la première seconde après un changement de taille n'est pas jugée
    }

    private void juger(long t, double fps, double vise) {
        boolean rate = fps < vise * BAS && (!baisse || fps < fpsAvant * 1.04);
        if (rate) {
            rang = rangAvant;
            repos = t + S;
        }
        if (baisse) {   // dessiner plus petit n'a rien donné : la carte n'est pas la limite, on rend la netteté
            if (rate) bloqueBas = t + attenteBas;
            attenteBas = rate ? Math.min(ATTENTE_MAX, attenteBas * 2) : ATTENTE_BAISSE;
        } else {
            if (rate) bloqueHaut = t + attenteHaut;
            attenteHaut = rate ? Math.min(ATTENTE_MAX, attenteHaut * 2) : ATTENTE_HAUSSE;
        }
        recommencer();
    }
}
