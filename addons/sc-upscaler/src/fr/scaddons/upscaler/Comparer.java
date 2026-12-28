package fr.scaddons.upscaler;

import fr.scaddons.upscaler.moteur.PurescaleConfig;
import fr.scaddons.upscaler.moteur.PurescaleConfig.FgEngine;
import fr.scaddons.upscaler.moteur.PurescaleConfig.Quality;
import fr.scaddons.upscaler.moteur.PurescaleConfig.UpscaleMode;
import fr.scaddons.upscaler.moteur.PurescaleRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * La ligne qui dit ce que le mod rapporte. F3 ouvert et joueur arrêté, le mod se met en pause un instant et mesure « sans », une fois par lieu.
 * Les réglages ne sont jamais touchés, et rien n'est estimé.
 */
public final class Comparer {
    private static final String K = "sc_upscaler.gain.";
    private static final long S = 1_000_000_000L, VALABLE = 600 * S, VALABLE_EN_ROUTE = 60 * S, CALME = 5 * S, APRES_ECHEC = 30 * S;
    private static final double LOIN = 16;
    private static final int GARDES = 24;

    /** Ce dont dépendent les images par seconde. Un seul changement et la mesure ne vaut plus. */
    private record Scene(Identifier monde, Situation.Lieu lieu, String shader, int largeur, int hauteur) {
        /** À bord d'un vaisseau qui avance, la place change sans arrêt. */
        boolean enRoute() {
            return lieu == Situation.Lieu.VOL || lieu == Situation.Lieu.ESPACE;
        }
    }

    private record Reglages(boolean actif, UpscaleMode mode, Quality qualite, int generation, FgEngine moteur, boolean douces, int distance, int limite, boolean vsync) {
    }

    private record Releve(Scene scene, Reglages reglages, Vec3 place, Gain.Resultat resultat, boolean longue) {
    }

    /** Les derniers lieux mesurés, le plus récent d'abord : y revenir ne coupe rien. */
    private static final List<Releve> RELEVES = new ArrayList<>();
    private static Gain cours;
    private static boolean longue;
    private static int echecs;
    private static long lance, agite, patience;
    private static Scene scene;
    private static Reglages reglages;
    private static Vec3 place;
    private static float lacet, tangage;

    private Comparer() {
    }

    static void image(long t) {
        if (cours != null) cours.image(t);
    }

    /** Le mod ne fait rien : il n'y a rien à comparer. */
    static boolean possible() {
        PurescaleConfig c = PurescaleConfig.get();
        return c.isActive() || c.isFrameGenActive();
    }

    /** La mesure de 15 secondes, demandée par le joueur. */
    static void lancer() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || cours != null && longue) return;
        finir();
        if (!possible()) {
            mc.player.sendSystemMessage(Component.translatable(K + "rien"));
            return;
        }
        commencer(mc, Gain.Duree.LONGUE);
        place = null;
    }

    private static void commencer(Minecraft mc, Gain.Duree duree) {
        longue = duree == Gain.Duree.LONGUE;
        if (!ici(mc)) {   // l'attente ne vaut que là où la mesure a raté ; gardée, elle arrêterait celle-ci dès son départ
            echecs = 0;
            patience = 0;
        }
        scene = lireScene(mc);
        reglages = lireReglages(mc);
        placer(mc);
        lance = System.nanoTime();
        cours = new Gain(lance, duree);
    }

    private static void placer(Minecraft mc) {
        place = mc.player.position();
        lacet = mc.player.getYRot();
        tangage = mc.player.getXRot();
    }

    private static boolean bouge(Minecraft mc, double distance, double angle) {
        return mc.player.position().distanceTo(place) > distance || Math.abs(Mth.wrapDegrees(mc.player.getYRot() - lacet)) > angle
            || Math.abs(mc.player.getXRot() - tangage) > angle;
    }

    /** Rend le mod à son état normal, quoi qu'il arrive. */
    private static void finir() {
        cours = null;
        if (PurescaleConfig.get().peekNative) {
            PurescaleConfig.get().peekNative = false;
            PurescaleRenderer.requestReset();
            Mesure.oublierRythme();
        }
    }

    /** Une mesure automatique s'arrête sans un mot : elle reprendra au prochain arrêt. */
    static void annuler(String raison) {
        if (cours == null) return;
        finir();
        var joueur = Minecraft.getInstance().player;
        if (longue && joueur != null) joueur.sendSystemMessage(Component.translatable(K + "annule", Component.translatable(K + "raison." + raison)));
    }

    static void tic(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            RELEVES.clear();
            patience = 0;
            finir();
            return;
        }
        long t = System.nanoTime();
        if (mc.player.hurtTime > 0 || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()) agite = t;
        if (cours == null) {
            if (automatique(mc, t) && trouver(mc) == null) commencer(mc, Gain.Duree.COURTE);
            return;
        }
        String non = longue ? empecheLongue(mc, t) : automatique(mc, t) && !bouge(mc, 0.2, 3) ? null : "bouge";
        if (non == null && !lireScene(mc).equals(scene)) non = "scene";
        if (non == null && !lireReglages(mc).equals(reglages)) non = "reglage";
        if (non != null) {
            if (!"attendre".equals(non)) annuler(non);
            return;
        }
        cours.tic(t, Mesure.affichees(), Mesure.plafond(), mc.options.enableVsync().get());
        switch (cours.phase()) {
            case RATE -> {
                patience = t + (APRES_ECHEC << Math.min(echecs++, 4));   // sinon une scène agitée ferait couper le mod sans arrêt
                annuler("varie");
            }
            case FINI -> {
                echecs = 0;
                Releve r = new Releve(scene, reglages, place, cours.resultat(), longue);
                RELEVES.removeIf(a -> vaut(a, r.scene, r.reglages, r.place, t));
                RELEVES.addFirst(r);
                if (RELEVES.size() > GARDES) RELEVES.removeLast();
                finir();
                Mesure.oublierRythme();
                if (longue) {
                    mc.player.sendOverlayMessage(ligne());
                    mc.player.sendSystemMessage(ligne());
                }
            }
            default -> {
                boolean couper = cours.phase() == Gain.Phase.SANS;
                if (PurescaleConfig.get().peekNative != couper) {
                    PurescaleConfig.get().peekNative = couper;
                    PurescaleRenderer.requestReset();
                }
                if (longue) mc.player.sendOverlayMessage(ligne());
            }
        }
    }

    /** F3 ouvert, mains libres, pas aux commandes. La génération DLSS refait la sortie d'écran à chaque bascule : seulement si le joueur le demande. */
    private static boolean automatique(Minecraft mc, long t) {
        PurescaleConfig c = PurescaleConfig.get();
        return c.enabled && (cours != null || possible()) && mc.debugEntries.isOverlayVisible() && Mesure.libre() && !patiente(mc, t)
            && (agite == 0 || t - agite > CALME) && !Situation.pilote() && !generationDlss();
    }

    /** Après une mesure ratée, on attend, mais seulement là où elle a raté : un autre lieu, shader ou réglage se mesure tout de suite. */
    private static boolean patiente(Minecraft mc, long t) {
        return t < patience && ici(mc);
    }

    /** Même scène, mêmes réglages et même endroit que la dernière mesure lancée. */
    private static boolean ici(Minecraft mc) {
        return scene != null && place != null && scene.equals(lireScene(mc)) && reglages.equals(lireReglages(mc))
            && (scene.enRoute() || mc.player.position().distanceTo(place) <= LOIN);
    }

    private static boolean generationDlss() {
        PurescaleConfig c = PurescaleConfig.get();
        return c.fgFactor >= 2 && c.fgEngine == FgEngine.DLSS_FG;
    }

    private static String empecheLongue(Minecraft mc, long t) {
        if (!Mesure.libre()) return t - lance > S ? "menu" : "attendre";   // la première seconde laisse au menu le temps de se fermer
        if (place == null) placer(mc);
        return !scene.enRoute() && bouge(mc, 1.5, 15) ? "bouge" : null;
    }

    private static Scene lireScene(Minecraft mc) {
        return new Scene(mc.level.dimension().identifier(), Situation.lieu(), Situation.nomShader(), mc.getWindow().getWidth(), mc.getWindow().getHeight());
    }

    private static Reglages lireReglages(Minecraft mc) {
        PurescaleConfig c = PurescaleConfig.get();
        return new Reglages(c.enabled, c.mode, c.quality, c.fgFactor, c.fgEngine, c.softTextures,
            mc.options.renderDistance().get(), mc.options.framerateLimit().get(), PurescaleRenderer.vsyncChoisie());
    }

    private static boolean vaut(Releve r, Scene s, Reglages g, Vec3 ici, long t) {
        boolean route = r.longue && s.enRoute();
        return r.scene.equals(s) && r.reglages.equals(g) && (route || ici.distanceTo(r.place) <= LOIN) && t - r.resultat.t() <= (route ? VALABLE_EN_ROUTE : VALABLE);
    }

    /** Null si rien n'a été mesuré ici avec ce shader et ces réglages. */
    private static Gain.Resultat trouver(Minecraft mc) {
        if (RELEVES.isEmpty()) return null;
        Scene s = lireScene(mc);
        Reglages g = lireReglages(mc);
        long t = System.nanoTime();
        for (Releve r : RELEVES) if (vaut(r, s, g, mc.player.position(), t)) return r.resultat;
        return null;
    }

    private static boolean pleineTaille() {
        PurescaleConfig c = PurescaleConfig.get();
        return c.quality == Quality.NATIVE_AA || c.quality == Quality.DYNAMIC && c.effectiveRenderScale() >= 0.999F;
    }

    static Component ligne() {
        Minecraft mc = Minecraft.getInstance();
        PurescaleConfig c = PurescaleConfig.get();
        if (!c.enabled) return Component.translatable(K + "arret", Mesure.affichees());
        if (cours != null && longue) return Component.translatable(K + "cours", Component.translatable(K + "phase." + EcranReglages.nom(cours.phase())), cours.reste(System.nanoTime()));
        Component mode = Component.translatable("sc_upscaler.qualite." + EcranReglages.nom(c.quality));
        boolean pleine = pleineTaille(), generation = c.fgFactor >= 2, coupe = c.peekNative;
        if (!coupe && !possible() && !pleine) return Component.translatable(K + "normal", mode, Mesure.affichees());
        Gain.Resultat r = trouver(mc);
        MutableComponent l;
        if (r != null) {
            Component avec = fps(generation, r.avec(), r.affichees());
            l = r.plafond() > 0 ? Component.translatable(K + "plafond", mode, avec, Math.round(r.sans()))
                : Component.translatable(K + "mesure", mode, avec, Math.round(r.sans()), signe(r.pourcent()));
            if (r.plafond() == 0 && r.vsync()) l.append(Component.translatable(K + "vsync"));
        } else if (coupe || cours != null && cours.phase() == Gain.Phase.CONTROLE) {
            return Component.translatable(K + "encours", mode);   // le mod est en pause : les images du moment ne sont pas les siennes
        } else {
            l = Component.translatable(K + "attente", mode, fps(generation && c.isFrameGenActive(), Mesure.reelles(), Mesure.affichees()), Component.translatable(K + pourquoi(mc)));
        }
        return pleine ? l.append(Component.translatable(K + "pleine")) : l;
    }

    /** Ce qui manque pour que la mesure se fasse. */
    private static String pourquoi(Minecraft mc) {
        if (!possible()) return "pareil";
        if (generationDlss()) return "menu";
        if (Situation.pilote()) return "pilote";
        if (patiente(mc, System.nanoTime())) return "varie";
        return mc.debugEntries.isOverlayVisible() ? "arret_toi" : "ouvre_f3";
    }

    private static Component fps(boolean generation, double reelles, double affichees) {
        return Component.translatable(K + (generation ? "fps.generation" : "fps"), Math.round(reelles), Math.round(affichees));
    }

    private static String signe(long p) {
        return p > 0 ? "+" + p : p < 0 ? "−" + -p : "0";
    }

    /** Le texte de F3 est dessiné à la place du compteur dès qu'une de ses lignes est allumée. */
    static boolean f3(Minecraft mc) {
        return !mc.debugEntries.getCurrentlyEnabled().isEmpty();
    }

    /** Le compteur, hors de F3. */
    static List<String> compteur(Font police, int largeur) {
        List<String> l = couper(police, largeur, ligne());
        l.addAll(couper(police, largeur, Mesure.rythme()));
        return l;
    }

    /** À droite, F3 a ses propres lignes : la nôtre ne prend que la moitié gauche et passe à la ligne sur un petit écran. */
    private static List<String> couper(Font police, int largeur, Component texte) {
        List<String> l = new ArrayList<>();
        for (FormattedText t : police.getSplitter().splitLines(texte.getString(), Math.max(120, largeur / 2 - 8), Style.EMPTY)) l.add(t.getString());
        return l;
    }

    /** Sous les images par seconde du jeu et la ligne de Sodium, dès que le mod est allumé : les lignes suivantes descendent, rien n'est recouvert. */
    public static void dansF3(List<String> gauche) {
        Minecraft mc = Minecraft.getInstance();
        PurescaleConfig c = PurescaleConfig.get();
        if (mc.player == null || mc.level == null || !c.enabled || !mc.debugEntries.isOverlayVisible() && !c.showOverlay) return;
        int ou = 0;
        for (int i = 0; i < gauche.size() && ou == 0; i++) if (gauche.get(i) != null && gauche.get(i).contains(" fps T:")) ou = i + 1;
        if (ou > 0 && ou < gauche.size() && gauche.get(ou) != null && gauche.get(ou).contains("p50")) ou++;
        gauche.addAll(ou, couper(mc.font, mc.getWindow().getGuiScaledWidth(), ligne()));
    }
}
