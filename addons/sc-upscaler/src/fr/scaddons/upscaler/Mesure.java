package fr.scaddons.upscaler;

import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason;
import fr.scaddons.upscaler.moteur.FrameTiming;
import fr.scaddons.upscaler.moteur.PurescaleConfig;
import fr.scaddons.upscaler.moteur.PurescaleConfig.Quality;
import fr.scaddons.upscaler.moteur.PurescaleRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Images réelles (le monde est vraiment redessiné) et images affichées (générées comprises), comptées à part. */
public final class Mesure {
    private static final FrameTiming REELLES = new FrameTiming();
    private static final Rythme RYTHME = new Rythme();
    private static final Comparaison COMPARAISON = new Comparaison();
    private static final Automatique AUTO = new Automatique();
    private static long attente, presentee, plafondLu;
    private static int plafond;

    private Mesure() {
    }

    /** Avant de savoir si le mod agit : la fenêtre peut avoir changé de taille. */
    public static void taille(int lignes) {
        PurescaleConfig c = PurescaleConfig.get();
        if (c.quality == Quality.DYNAMIC) c.dynamicScale = AUTO.taille(lignes);
    }

    /** Appelé avant le dessin du monde, seulement quand le mod agit. */
    public static void imageReelle() {
        long t = System.nanoTime();
        REELLES.recordWorldRender(t);
        if (generation()) Comparer.image(t);
        PurescaleConfig c = PurescaleConfig.get();
        if (generation()) noter(t);
        if (c.quality == Quality.DYNAMIC && !c.isVendorUpscaler()) c.dynamicScale = AUTO.image(t, c.targetFps.value, plafond(), libre());
    }

    /** Juste avant que le jeu attende la carte graphique. */
    public static void avantAttente() {
        attente = System.nanoTime();
    }

    /** L'image vient d'être envoyée à l'écran. */
    public static void apresAttente() {
        long t = System.nanoTime();
        boolean utile = libre();
        if (!generation()) {
            noter(t);
            Comparer.image(t);
            if (utile) COMPARAISON.image(t, points(), plafond());
            else COMPARAISON.pause();
            if (utile && presentee != 0 && attente > presentee) RYTHME.attente(t - attente, t - presentee);
        } else COMPARAISON.oublier();
        presentee = utile ? t : 0;
    }

    /** Points du monde dessinés par image. */
    private static double points() {
        PurescaleConfig c = PurescaleConfig.get();
        var fenetre = Minecraft.getInstance().getWindow();
        double cote = c.isActive() ? c.effectiveRenderScale() : 1;
        return cote * cote * fenetre.getWidth() * fenetre.getHeight();
    }

    private static void noter(long t) {
        if (libre()) RYTHME.image(t);
        else RYTHME.pause();
    }

    /** Dans un menu ou loin du clavier, le jeu ralentit exprès : rien à mesurer. */
    static boolean libre() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.gui.screen() == null && mc.getFramerateLimitTracker().getThrottleReason() == FramerateThrottleReason.NONE;
    }

    /** Limite d'images du jeu ou, avec la synchronisation verticale, de l'écran ; 0 s'il n'y en a pas. */
    static int plafond() {
        long t = System.nanoTime();
        if (plafondLu == 0 || t - plafondLu > 500_000_000L) {   // la fréquence de l'écran se demande au système : deux fois par seconde suffisent
            plafondLu = t;
            plafond = lirePlafond();
        }
        return plafond;
    }

    private static int lirePlafond() {
        Minecraft mc = Minecraft.getInstance();
        int limite = mc.getFramerateLimitTracker().getFramerateLimit(), ecran = mc.options.enableVsync().get() ? mc.getWindow().getRefreshRate() : 0;
        if (limite >= 260) limite = 0;
        return limite <= 0 ? Math.max(0, ecran) : ecran <= 0 ? limite : Math.min(limite, ecran);
    }

    /** Autre lieu ou autre shader : la comparaison des tailles ne vaut plus. Un simple réglage, lui, sert à la faire. */
    static void changerDeScene() {
        COMPARAISON.oublier();
        oublier();
    }

    /** Les secondes sans le mod ne sont pas celles du joueur. */
    static void oublierRythme() {
        RYTHME.oublier();
    }

    static void oublier() {
        RYTHME.oublier();
        AUTO.oublier();
    }

    static Rythme.Limite limite() {
        return RYTHME.limite(reelles(), plafond(), COMPARAISON.verdict(System.nanoTime()));
    }

    /** Deuxième ligne du compteur. */
    static Component rythme() {
        int lent = RYTHME.lent(System.nanoTime());
        return Component.translatable("sc_upscaler.rythme", lent == 0 ? "…" : lent,
            Component.translatable("sc_upscaler.limite." + (generation() ? "generation" : EcranReglages.nom(limite()))));
    }

    /** Sans génération, les deux chiffres sont celui du jeu. */
    static int reelles() {
        return generation() ? (int) Math.round(REELLES.recentFps()) : Minecraft.getInstance().getFps();
    }

    static int affichees() {
        return PurescaleRenderer.dlssgActive() ? Math.round(PurescaleRenderer.nativePresentedFps()) : Minecraft.getInstance().getFps();
    }

    static boolean generation() {
        return PurescaleConfig.get().isFrameGenActive();
    }
}
