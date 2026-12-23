package fr.scaddons.camera;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Réglages gardés dans config/sc_camera.properties. */
public final class Reglages {
    public static final double DISTANCE_MIN = 1.5, DISTANCE_MAX = 16.0;
    public static final double SENSIBILITE_MIN = 0.25, SENSIBILITE_MAX = 2.0;
    private static final double ZOOM_MIN = 0.1, ZOOM_MAX = 10.0;
    public static final double LONGUE_VUE_MIN = 1.5, LONGUE_VUE_MAX = 20.0;
    private static final Logger LOG = LoggerFactory.getLogger("sc_camera");
    private static final Path FICHIER = FabricLoader.getInstance().getConfigDir().resolve("sc_camera.properties");

    /** La vue libre fait partie du cycle de F5. */
    public static boolean active = true;
    public static double sensibilite = 1.0;
    /** Distance à pied, en blocs, pour un joueur de taille normale. */
    public static double distance = 5.0;
    /** Zoom aux commandes d'un vaisseau : 1 = distance adaptée à sa taille. */
    public static double zoomVaisseau = 1.0;

    /** Grossissement au moment où on appuie sur la touche de zoom. */
    public static double longueVue = 4.0;

    private static boolean modifie;

    private Reglages() {
    }

    static void lire() {
        if (!Files.exists(FICHIER)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FICHIER)) {
            p.load(r);
        } catch (IOException | IllegalArgumentException e) {
            LOG.warn("Réglages illisibles, valeurs par défaut", e);
        }
        active = Boolean.parseBoolean(p.getProperty("active", "true"));
        sensibilite = nombre(p, "sensibilite", sensibilite, SENSIBILITE_MIN, SENSIBILITE_MAX);
        distance = nombre(p, "distance", distance, DISTANCE_MIN, DISTANCE_MAX);
        zoomVaisseau = nombre(p, "zoomVaisseau", zoomVaisseau, ZOOM_MIN, ZOOM_MAX);
        longueVue = nombre(p, "longueVue", longueVue, LONGUE_VUE_MIN, LONGUE_VUE_MAX);
    }

    private static double nombre(Properties p, String cle, double defaut, double min, double max) {
        try {
            double v = Double.parseDouble(p.getProperty(cle, "" + defaut));
            return Double.isFinite(v) ? Math.clamp(v, min, max) : defaut;
        } catch (NumberFormatException e) {
            return defaut;
        }
    }

    static void marquer() {
        modifie = true;
    }

    /** Écrit seulement si quelque chose a changé. */
    static void enregistrer() {
        if (!modifie) return;
        modifie = false;
        Properties p = new Properties();
        p.setProperty("active", "" + active);
        p.setProperty("sensibilite", "" + sensibilite);
        p.setProperty("distance", "" + distance);
        p.setProperty("zoomVaisseau", "" + zoomVaisseau);
        p.setProperty("longueVue", "" + longueVue);
        try (Writer w = Files.newBufferedWriter(FICHIER)) {
            p.store(w, "SpaceCraft Camera");
        } catch (IOException e) {
            LOG.warn("Réglages non enregistrés", e);
        }
    }
}
