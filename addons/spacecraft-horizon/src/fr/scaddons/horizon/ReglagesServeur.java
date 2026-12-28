package fr.scaddons.horizon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** config/sc_horizon-serveur.json : c'est le serveur qui décide de ce qui part vers les joueurs. */
public final class ReglagesServeur {
    public static final int MAX = 10_000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ReglagesServeur courant = new ReglagesServeur();

    /** Distance maximale en blocs ; 0 = coupé. */
    public int distanceVaisseaux = 4000;
    public int distanceJoueurs = 1500;
    /** Envoyer le pseudo des joueurs lointains (sinon il ne quitte jamais le serveur). */
    public boolean pseudos = false;
    /** Montrer les vaisseaux posés dans une zone non chargée, à leur dernière position. */
    public boolean vaisseauxEndormis = true;
    /** Au plus ce nombre de vaisseaux par joueur (les plus gros à l'écran d'abord). */
    public int vaisseauxParJoueur = 64;
    /** Débit maximal des formes de vaisseaux, par joueur. */
    public int kiloOctetsParSeconde = 128;
    /** Fabriquer le terrain jamais visité pour Distant Horizons, Terre et espace. */
    public boolean lointain = true;
    /** Durée moyenne des ticks (ms) au-dessus de laquelle la fabrication attend ; un tick dispose de 50 ms. */
    public int lointainSeuilMs = 30;
    /** Sections de 4 x 4 chunks fabriquées à la fois (au plus le nombre de fils de Distant Horizons). */
    public int lointainFils = 1;
    /** Distance maximale en chunks autour de chaque joueur (au plus celle réglée dans Distant Horizons). */
    public int lointainRayon = 512;

    public static ReglagesServeur get() {
        return courant;
    }

    private static Path fichier() {
        return FabricLoader.getInstance().getConfigDir().resolve("sc_horizon-serveur.json");
    }

    static void charger() {
        try {
            if (Files.exists(fichier())) {
                ReglagesServeur r = GSON.fromJson(Files.readString(fichier()), ReglagesServeur.class);
                if (r != null) courant = r;
            }
        } catch (IOException | RuntimeException e) {
            Horizon.LOG.warn("Réglages serveur illisibles, valeurs par défaut : {}", e.toString());
        }
        courant.distanceVaisseaux = Math.clamp(courant.distanceVaisseaux, 0, MAX);
        courant.distanceJoueurs = Math.clamp(courant.distanceJoueurs, 0, MAX);
        courant.vaisseauxParJoueur = Math.clamp(courant.vaisseauxParJoueur, 1, 256);
        courant.kiloOctetsParSeconde = Math.clamp(courant.kiloOctetsParSeconde, 8, 4096);
        courant.lointainSeuilMs = Math.clamp(courant.lointainSeuilMs, 5, 50);
        courant.lointainFils = Math.clamp(courant.lointainFils, 1, 16);
        courant.lointainRayon = Math.clamp(courant.lointainRayon, 32, 4096);
        enregistrer();
    }

    static void enregistrer() {
        try {
            Files.writeString(fichier(), GSON.toJson(courant));
        } catch (IOException e) {
            Horizon.LOG.warn("Réglages serveur non enregistrés : {}", e.toString());
        }
    }
}
