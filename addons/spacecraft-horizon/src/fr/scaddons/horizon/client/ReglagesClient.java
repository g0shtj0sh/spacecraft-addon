package fr.scaddons.horizon.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import fr.scaddons.horizon.Horizon;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** config/sc_horizon-client.json : ce que CE joueur veut voir (le serveur garde le dernier mot). */
public final class ReglagesClient {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ReglagesClient courant = new ReglagesClient();

    public int distanceVaisseaux = 4000;
    public int distanceJoueurs = 1500;
    public boolean pseudos = true;
    /** Point lumineux quand un joueur est trop petit à l'écran. */
    public boolean reperes = true;
    /** 0 = rapide, 1 = normal, 2 = fin. */
    public int qualite = 1;

    public static ReglagesClient get() {
        return courant;
    }

    private static Path fichier() {
        return FabricLoader.getInstance().getConfigDir().resolve("sc_horizon-client.json");
    }

    static void charger() {
        try {
            if (Files.exists(fichier())) {
                ReglagesClient r = GSON.fromJson(Files.readString(fichier()), ReglagesClient.class);
                if (r != null) courant = r;
            }
        } catch (Exception e) {
            Horizon.LOG.warn("Réglages illisibles, valeurs par défaut : {}", e.toString());
        }
        courant.qualite = Math.clamp(courant.qualite, 0, 2);
    }

    static void enregistrer() {
        try {
            Files.writeString(fichier(), GSON.toJson(courant));
        } catch (Exception e) {
            Horizon.LOG.warn("Réglages non enregistrés : {}", e.toString());
        }
    }
}
