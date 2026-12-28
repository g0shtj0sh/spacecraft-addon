package fr.scaddons.upscaler;

import fr.scaddons.upscaler.moteur.Purescale;
import fr.scaddons.upscaler.moteur.PurescaleConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;

/**
 * Où se trouve le joueur et si un shader est actif, lus deux fois par seconde. Sans SpaceCraft on est toujours au sol, sans Iris jamais avec
 * un shader. Rien n'est changé dans ces mods.
 */
final class Situation {
    enum Lieu { SOL, VOL, ESPACE, CAMERA }

    /** Une valeur ne compte que si elle tient : s'asseoir un instant ou recharger un shader ne change rien. */
    static final class Stable<T> {
        private final int fois;
        private T retenue, vue;
        private int suite;

        Stable(T depart, int fois) {
            retenue = vue = depart;
            this.fois = fois;
        }

        /** Vrai quand la valeur retenue vient de changer. */
        boolean lire(T v) {
            suite = v.equals(vue) ? suite + 1 : 1;
            vue = v;
            if (v.equals(retenue) || suite < fois) return false;
            retenue = v;
            return true;
        }

        T valeur() {
            return retenue;
        }
    }

    /** À partir de là, les vaisseaux chargés pèsent surtout sur le processeur. Seuil raisonné, pas mesuré. */
    static final int GROS = 10_000;
    private static final int PAS = 10;
    private static final Stable<Lieu> LIEU = new Stable<>(Lieu.SOL, 4);
    private static final Stable<Boolean> SHADER = new Stable<>(null, 3);
    private static boolean spacecraft = FabricLoader.getInstance().isModLoaded("spacecraft"), iris = FabricLoader.getInstance().isModLoaded("iris");
    private static int tics;

    private Situation() {
    }

    static Lieu lieu() {
        return LIEU.valeur();
    }

    static boolean shader() {
        return Boolean.TRUE.equals(SHADER.valeur());
    }

    static void tic(Minecraft mc) {
        if (mc.player == null || mc.level == null || ++tics % PAS != 0) return;
        // Terre, espace et vue caméra n'ont pas le même poids : ce que l'Automatique avait conclu ne vaut plus.
        if (LIEU.lire(lireLieu())) Mesure.changerDeScene();
        // Pas pendant un menu : les boutons montreraient d'autres réglages sous la souris.
        if (mc.gui.screen() == null) {
            SHADER.lire(lireShader());
            if (SHADER.valeur() != null && PurescaleConfig.get().utiliser(SHADER.valeur())) {
                EcranConseil.oublier();
                ScUpscaler.appliquer();
                Mesure.changerDeScene();
            }
        }
    }

    private static Lieu lireLieu() {
        if (!spacecraft) return Lieu.SOL;
        try {
            return AvecSpaceCraft.lieu();
        } catch (LinkageError | RuntimeException e) {
            spacecraft = false;
            Purescale.LOGGER.warn("[SC Upscaler] situation de vol illisible : conseil et Automatique font sans", e);
            return Lieu.SOL;
        }
    }

    /** Aux commandes, à l'arrêt ou non. */
    static boolean pilote() {
        try {
            return spacecraft && AvecSpaceCraft.pilote();
        } catch (LinkageError | RuntimeException e) {
            return false;
        }
    }

    /** Nom du shader et numéro de son chargement : changer de shader ou de réglage de shader le change. Vide sans shader. */
    static String nomShader() {
        if (!iris || !lireShader()) return "";
        try {
            return net.irisshaders.iris.Iris.getCurrentPackName() + "#" + net.irisshaders.iris.Iris.getPipelineManager().getVersionCounterForSodiumShaderReload();
        } catch (LinkageError | RuntimeException e) {
            return "?";
        }
    }

    /** Blocs de tous les vaisseaux chargés. */
    static int blocs() {
        if (!spacecraft || Minecraft.getInstance().level == null) return 0;
        try {
            return AvecSpaceCraft.blocs();
        } catch (LinkageError | RuntimeException e) {
            return 0;
        }
    }

    private static boolean lireShader() {
        if (!iris) return false;
        try {
            return IrisApi.getInstance().isShaderPackInUse();
        } catch (LinkageError | RuntimeException e) {
            iris = false;
            return false;
        }
    }
}
