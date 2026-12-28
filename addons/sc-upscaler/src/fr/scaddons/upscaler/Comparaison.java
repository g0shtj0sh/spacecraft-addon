package fr.scaddons.upscaler;

/**
 * Dessiner moins de points aide-t-il ici ? Constaté, jamais deviné : images par seconde juste avant et juste après un changement de taille
 * (mod allumé ou coupé, qualité, Automatique). Une carte en retard peut l'être à cause des ombres, que la taille de l'image ne change pas. Calcul pur.
 */
final class Comparaison {
    enum Verdict { INCONNU, AIDE, INUTILE }

    private static final long S = 1_000_000_000L, VALABLE = 120 * S;
    private static final int SECONDES = 3, ESSAIS = 10;
    /** Part du gain idéal (deux fois moins de points, deux fois plus d'images). Entre les deux seuils, on ne tranche pas. */
    private static final double INUTILE = 0.15, AIDE = 0.25;

    private final double[] fps = new double[SECONDES];
    private int pleines, images;
    private long derniere, temps, repos, change, jugeA;
    private double points, avantFps, avantPoints;
    private Verdict verdict = Verdict.INCONNU;

    /** Autre lieu, autre shader : rien de ce qui a été vu ne vaut encore. */
    void oublier() {
        recommencer();
        derniere = 0;
        points = avantFps = 0;
        verdict = Verdict.INCONNU;
    }

    private void recommencer() {
        pleines = images = 0;
        temps = repos = 0;
    }

    /** Menu, fenêtre réduite : la prochaine durée ne compte pas, mais on se souvient d'avant (la taille se change dans un menu). */
    void pause() {
        derniere = 0;
    }

    /** @param dessines points dessinés par image ; plafond : limite du jeu ou de l'écran, 0 s'il n'y en a pas */
    void image(long t, double dessines, int plafond) {
        long dt = t - derniere;
        boolean suite = derniere != 0 && dt > 0 && dt < S;
        derniere = t;
        if (Math.abs(dessines - points) > points * 0.02) {
            double rapport = Math.max(dessines, points) / Math.min(dessines, points);
            avantFps = points > 0 && rapport >= 1.25 ? stable() : 0;
            avantPoints = points;
            points = dessines;
            change = t;
            recommencer();
            repos = 2 * S;   // textures refaites : ces deux secondes ne sont pas jugées
            return;
        }
        if (!suite) return;
        if (repos > 0) {
            repos -= dt;
            return;
        }
        temps += dt;
        images++;
        if (temps < S) return;
        double f = images * (double) S / temps;
        images = 0;
        temps = 0;
        if (plafond > 0 && f >= plafond * 0.95) {   // un jeu plafonné ne montre aucun gain
            pleines = 0;
            avantFps = 0;
            return;
        }
        fps[pleines++ % SECONDES] = f;
        if (avantFps > 0) juger(t);
    }

    private void juger(long t) {
        double apres = stable();
        if (apres > 0 && t - change < VALABLE) {
            boolean reduit = points < avantPoints;
            double gain = reduit ? apres / avantFps : avantFps / apres, ideal = reduit ? avantPoints / points : points / avantPoints;
            double part = (gain - 1) / (ideal - 1);
            verdict = part <= INUTILE ? Verdict.INUTILE : part >= AIDE ? Verdict.AIDE : Verdict.INCONNU;
            jugeA = t;
        }
        if (apres > 0 || pleines >= ESSAIS || t - change >= VALABLE) avantFps = 0;
    }

    /** Moyenne des trois dernières secondes, 0 si elles manquent ou si elles varient trop pour comparer. */
    private double stable() {
        if (pleines < SECONDES) return 0;
        double min = Double.MAX_VALUE, max = 0, somme = 0;
        for (double f : fps) {
            min = Math.min(min, f);
            max = Math.max(max, f);
            somme += f;
        }
        return max <= min * 1.15 ? somme / SECONDES : 0;
    }

    Verdict verdict(long t) {
        return t - jugeA < VALABLE ? verdict : Verdict.INCONNU;
    }
}
