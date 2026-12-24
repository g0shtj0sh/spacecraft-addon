package fr.scaddons.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Longue-vue : touche maintenue = champ de vision resserré, molette = plus ou moins, dans toutes les vues.
 * La touche « tourner la caméra » + molette fait pareil là où elle ne règle pas déjà une distance de caméra : surtout en 1re personne.
 */
public final class Zoom {
    private static final double CRAN = 1.2;
    private static final double VITESSE = 16.0;
    /** En dehors de ces angles l'image casse : tremblement en dessous, bords étirés à l'infini au-dessus. */
    private static final double CHAMP_MIN = 0.1, CHAMP_MAX = 150.0;
    private static final double NEGLIGEABLE = 1e-3;

    private static boolean tenu;
    /** Zoom commencé à la molette, jusqu'au relâchement de la touche « tourner la caméra ». */
    private static boolean geste;
    private static double champNormal = 70.0;
    /** Logarithmes du grossissement : un cran de molette fait toujours le même effet, à ×2 comme à ×200. */
    private static double voulu, actuel;

    private Zoom() {
    }

    /** Une fois par image, avant le calcul de la caméra. */
    static void avancer(double dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer joueur = mc.player;
        if (joueur == null || !joueur.isAlive()) {
            couper();
            return;
        }
        boolean appui = mc.gui.screen() == null && SpaceCraftCamera.toucheLongueVue().isDown();
        if (appui != tenu) {
            voulu = appui ? borner(Math.log(Reglages.longueVue)) : 0.0;
            geste = false;
        }
        tenu = appui;
        if (geste && !gestePossible()) {
            geste = false;
            voulu = 0.0;
        }
        actuel += (voulu - actuel) * (1.0 - Math.exp(-dt * VITESSE));
        if (Math.abs(voulu - actuel) < NEGLIGEABLE) actuel = voulu;
    }

    static void couper() {
        tenu = false;
        geste = false;
        voulu = 0.0;
        actuel = 0.0;
    }

    /** Vrai si la molette ne sert qu'au zoom pour l'instant. */
    public static boolean prendMolette() {
        return tenu || gestePossible();
    }

    private static boolean gestePossible() {
        Minecraft mc = Minecraft.getInstance();
        return SpaceCraftCamera.toucheZoom().isDown() && mc.gui.screen() == null && mc.isWindowActive() && !VueLibre.active()
            && !VuesDeportees.enCours()
            && (mc.options.getCameraType().isFirstPerson() || !SpaceCraftCamera.SPACECRAFT || !AvecSpaceCraft.regleDistance());
    }

    public static void molette(int crans) {
        if (!tenu) geste = true;
        voulu = borner(voulu + crans * Math.log(CRAN));
    }

    public static float champ(float normal) {
        champNormal = normal;
        return actuel == 0.0 ? normal : (float) Math.clamp(angle(normal, actuel), CHAMP_MIN, CHAMP_MAX);
    }

    /** La souris ralentit autant que l'image grossit ; elle n'accélère jamais. */
    public static double souris() {
        return actuel <= 0.0 ? 1.0 : Math.exp(-actuel);
    }

    private static double angle(double normal, double zoom) {
        return 2.0 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(normal) / 2.0) * Math.exp(-zoom)));
    }

    private static double borner(double zoom) {
        double t = Math.tan(Math.toRadians(champNormal) / 2.0);
        return Math.clamp(zoom, Math.log(t / Math.tan(Math.toRadians(CHAMP_MAX) / 2.0)), Math.log(t / Math.tan(Math.toRadians(CHAMP_MIN) / 2.0)));
    }

    static String etat() {
        return String.format(java.util.Locale.ROOT, "zoom=%.3f tenu=%b geste=%b", Math.exp(actuel), tenu, geste);
    }
}
