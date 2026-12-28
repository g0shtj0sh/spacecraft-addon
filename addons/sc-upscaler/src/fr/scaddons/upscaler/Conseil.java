package fr.scaddons.upscaler;

import fr.scaddons.upscaler.Cartes.Carte;
import fr.scaddons.upscaler.Cartes.Vitesse;
import fr.scaddons.upscaler.moteur.PurescaleConfig.Quality;
import fr.scaddons.upscaler.moteur.PurescaleConfig.TargetFps;
import fr.scaddons.upscaler.moteur.PurescaleConfig.UpscaleMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Réglage de départ proposé, avec ses raisons. Choix raisonnés ; seul mesuré en jeu : Intégré vaut FSR 1 en vitesse avec Photon (une RTX 5060 Ti, 1440p). Jamais de téléchargement ni de génération.
 * mode nul : ne rien changer à l'image.
 */
record Conseil(UpscaleMode mode, Quality qualite, TargetFps vise, List<String> raisons) {
    /** @param memoire mémoire de la carte en Mo, 0 si on ne sait pas la lire ; dlssPret : fichiers déjà là et contrôlés ;
     *  fixe : on vient de constater que dessiner plus petit n'aide pas */
    record Machine(Carte carte, int memoire, boolean batterie, int largeur, int hauteur, boolean processeur, boolean fixe, boolean dlssPret, boolean dlssPermis,
        boolean shader, Situation.Lieu lieu, int blocs) {
    }

    /** En dessous, la génération ajoute surtout du flou et du retard. */
    static final int GENERATION_MIN = 50;
    /** Moins de lignes dessinées, et l'image devient trop floue pour être conseillée. */
    static final int LIGNES_MIN = 540;
    /** Sous 3,5 Go, chaque texture de travail en moins compte. */
    static final int MEMOIRE_JUSTE = 3500;

    /** Méthodes DLSS, de la plus nette à la plus légère, avec la part de chaque côté qu'elles dessinent. */
    private static final Quality[] DLSS = {Quality.NATIVE_AA, Quality.QUALITY, Quality.BALANCED, Quality.PERFORMANCE};
    private static final double[] PARTS = {1, 2 / 3.0, 0.58, 0.5};

    /** La plus nette que la carte devrait tenir, sans descendre sous {@link #LIGNES_MIN} lignes. */
    static Quality dlss(Carte carte, int largeur, int hauteur, boolean batterie) {
        double part = Cartes.partDessinee(carte, largeur, hauteur, batterie) + 0.01;
        int i = 0;
        while (PARTS[i] > part && Math.round(hauteur * PARTS[i + 1]) >= LIGNES_MIN) i++;
        return DLSS[i];
    }

    static Conseil pour(Machine m) {
        // Dessiner moins de points ne soulage pas le processeur : on ne touche pas à l'image.
        List<String> raisons = new ArrayList<>();
        if (m.processeur) {
            raisons.add("processeur");
            if (m.blocs >= Situation.GROS) raisons.add("vaisseaux");
            if (m.lieu == Situation.Lieu.VOL) raisons.add("vol");
            if (m.lieu == Situation.Lieu.CAMERA) raisons.add("camera");
            return new Conseil(null, null, null, raisons);
        }
        if (m.fixe) return new Conseil(null, null, null, List.of("fixe"));
        Vitesse v = m.carte.vitesse();
        long points = (long) m.largeur * m.hauteur;
        boolean grande = points > 2_400_000;   // au-delà de 1920 x 1200
        boolean memoire = v != Vitesse.INTEGREE && m.memoire > 0 && m.memoire < MEMOIRE_JUSTE;
        raisons.add(EcranReglages.nom(v));
        if (memoire) raisons.add("memoire");
        if (m.batterie) raisons.add("batterie");
        if (m.largeur >= m.hauteur * 2.1) raisons.add("large");
        else if (grande) raisons.add("grande");
        if (m.hauteur * Automatique.TAILLES[0] < LIGNES_MIN) raisons.add("lignes");

        if (m.lieu == Situation.Lieu.ESPACE) raisons.add("espace");
        if (m.lieu == Situation.Lieu.CAMERA) raisons.add("camera");
        if (m.shader) raisons.add("shader");
        else if (m.carte.rtx() && m.dlssPret && !memoire) {
            raisons.add("dlss");
            return new Conseil(UpscaleMode.DLSS, dlss(m.carte, m.largeur, m.hauteur, m.batterie), TargetFps.FPS60, raisons);
        }
        // FSR 1 est la méthode la plus légère : une seule image, aucun mouvement à calculer, pas de textures de travail en plus.
        boolean legere = v == Vitesse.INTEGREE || v == Vitesse.INCONNUE || memoire || m.batterie || v == Vitesse.PETITE && grande;
        if (m.carte.rtx() && m.dlssPermis && !m.dlssPret && !memoire && !m.shader) raisons.add("dlss_possible");
        return new Conseil(legere ? UpscaleMode.FSR1 : UpscaleMode.XAIS2_ULTRA, Quality.DYNAMIC,
            v == Vitesse.INTEGREE || m.batterie || m.shader && v != Vitesse.CORRECTE ? TargetFps.FPS45 : TargetFps.FPS60, raisons);
    }

    /** Distance à essayer quand le processeur limite : un quart de moins, jamais sous le minimum ; la même si elle est déjà basse. */
    static int distance(int actuelle, int minimum) {
        return actuelle <= minimum ? actuelle : Math.max(minimum, actuelle * 3 / 4);
    }
}
