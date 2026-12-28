package fr.scaddons.upscaler;

/**
 * Ce que le mod rapporte, mesuré sur place : avec, sans, puis avec de nouveau. Si les deux « avec » ne se ressemblent pas, la scène a changé
 * et aucun chiffre n'est donné. Calcul pur : ni Minecraft, ni estimation.
 */
final class Gain {
    enum Phase { AVEC, SANS, CONTROLE, FINI, RATE }

    /** @param affichees images affichées, générées comprises ; plafond : limite atteinte pendant une phase, 0 si aucune */
    record Resultat(double avec, double sans, double affichees, int plafond, boolean vsync, long t) {
        long pourcent() {
            return Math.round((avec / sans - 1) * 100);
        }
    }

    private static final long S = 1_000_000_000L;

    /** Pour chaque phase : temps laissé au jeu (textures refaites, historique vide), puis temps mesuré. */
    enum Duree {
        LONGUE(2000, 3000, 2000, 3000, 2000, 3000),
        /** « avec » se mesure pendant que le joueur s'arrête : seules les 1,7 s de « sans » se voient. */
        COURTE(500, 1500, 500, 1200, 500, 1000);

        private final long[] repos = new long[3], mesure = new long[3];

        Duree(int... ms) {
            for (int i = 0; i < 3; i++) {
                repos[i] = ms[2 * i] * 1_000_000L;
                mesure[i] = ms[2 * i + 1] * 1_000_000L;
            }
        }

        long total() {
            long t = 0;
            for (int i = 0; i < 3; i++) t += repos[i] + mesure[i];
            return t;
        }
    }

    private static final int IMAGES_MIN = 10;
    /** Écart toléré entre les deux mesures « avec ». */
    private static final double DERIVE = 1.12;

    private final long debut;
    private final Duree duree;
    private Phase phase = Phase.AVEC;
    private long depuis, premiere, derniere;
    private int images, releves, plafond;
    private double somme, avec1, affichees, sans;
    private boolean vsync;
    private Resultat resultat;

    Gain(long t, Duree duree) {
        this.duree = duree;
        debut = depuis = t;
    }

    Phase phase() {
        return phase;
    }

    Resultat resultat() {
        return resultat;
    }

    int reste(long t) {
        return (int) Math.max(0, (duree.total() - (t - debut) + S - 1) / S);
    }

    private boolean mesure(long t) {
        return phase.ordinal() <= Phase.CONTROLE.ordinal() && t - depuis >= duree.repos[phase.ordinal()];
    }

    /** Une image du monde vraiment dessinée. */
    void image(long t) {
        if (!mesure(t)) return;
        if (images++ == 0) premiere = t;
        derniere = t;
    }

    /** Appelé à chaque tic : fait avancer les phases même si plus aucune image n'arrive. */
    void tic(long t, double montrees, int limite, boolean synchro) {
        if (!mesure(t)) return;
        somme += montrees;
        releves++;
        vsync |= synchro;
        if (t - depuis < duree.repos[phase.ordinal()] + duree.mesure[phase.ordinal()]) return;
        if (images < IMAGES_MIN || derniere <= premiere) {
            phase = Phase.RATE;
            return;
        }
        double fps = (images - 1) * (double) S / (derniere - premiere), vues = Math.max(fps, somme / releves);
        if (limite > 0 && vues >= limite * 0.95) plafond = limite;
        switch (phase) {
            case AVEC -> {
                avec1 = fps;
                affichees = vues;
                phase = Phase.SANS;
            }
            case SANS -> {
                sans = fps;
                phase = Phase.CONTROLE;
            }
            default -> {
                if (Math.max(avec1, fps) > Math.min(avec1, fps) * DERIVE) {
                    phase = Phase.RATE;
                    return;
                }
                resultat = new Resultat((avec1 + fps) / 2, sans, affichees, plafond, vsync, t);
                phase = Phase.FINI;
            }
        }
        depuis = t;
        images = releves = 0;
        somme = 0;
    }
}
