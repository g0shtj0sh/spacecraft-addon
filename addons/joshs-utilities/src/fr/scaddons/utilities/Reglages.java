package fr.scaddons.utilities;
import com.google.gson.*;
import java.nio.file.*;
import net.fabricmc.loader.api.FabricLoader;

/** Réglages du serveur : config/joshs_utilities.json, relu au démarrage. Un module coupé ne fait plus rien, ses blocs restent. */
public final class Reglages {
    public boolean camouflage = true, bouclier = true, champ = true, stockage = true, aspirateur = true, sono = true;
    /** Puissances en MW. */
    public double champMwParCase = 0.01, stockageMw = 0.05, aspirateurMw = 0.2, bouclierMwRepos = 0.5, bouclierMwRecharge = 4, camouflageMwParBloc = 0.004, camouflageMwMin = 1;
    /** Réserve du bouclier en points d'intégrité, recharge par seconde à pleine puissance, panne après rupture. */
    public double bouclierBase = 3000, bouclierParBloc = 4, bouclierRecharge = 120; public int bouclierPanneS = 15;
    public double camouflageSecondes = 180, camouflageRechargeFois = 0.5; /** Vrai : imposé à tous ; faux : chaque module a son réglage. */ public boolean camouflageCoupeSiTirImpose = false, camouflageCoupeSiToucheImpose = false;
    public int champCoteMax = 24, champDistance = 12, porteeMax = 9;
    /** Bouclier « sur menace » : levé ce temps après un choc, et sa part de la puissance de repos en attendant. */
    public int bouclierMenaceS = 30; public double bouclierVeille = 0.25;
    /** Sono : portée la plus grande (blocs), secondes entre deux sons, MW au repos et par haut-parleur et bloc de portée. */
    public int sonoPorteeMax = 500, sonoDelaiS = 5; public double sonoMw = 0.06, sonoMwParBloc = 0.0006;
    /** Jukebox. jukeboxSites : sites où une adresse collée est permise (« exemple.org » ou « *.exemple.org ») ; vide = aucun. jukeboxYoutube : permet les liens YouTube, lus par chaque joueur avec le lecteur officiel. jukeboxRadios : {"nom", "adresse" en https, "libre"}. */
    public boolean jukebox = true, jukeboxVideMuetImpose = false, jukeboxYoutube = true; public int jukeboxPorteeMax = 100, jukeboxMax = 16, jukeboxDelaiS = 2, jukeboxMoMax = 20; public double jukeboxMw = 0.02, jukeboxMwParEnceinte = 0.01;
    public java.util.List<String> jukeboxSites = new java.util.ArrayList<>(); public java.util.List<Musiques.Radio> jukeboxRadios = new java.util.ArrayList<>();
    public static Reglages r = new Reglages();

    static void lire() {
        Path f = FabricLoader.getInstance().getConfigDir().resolve(Utilities.ID + ".json"); Gson g = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.exists(f)) { Reglages lus = g.fromJson(Files.readString(f), Reglages.class); if (lus != null) r = lus; if (r.jukeboxSites == null) r.jukeboxSites = new java.util.ArrayList<>(); if (r.jukeboxRadios == null) r.jukeboxRadios = new java.util.ArrayList<>(); r.jukeboxMoMax = Math.clamp(r.jukeboxMoMax, 1, 200); }
            Files.writeString(f, g.toJson(r));
        } catch (Exception e) { Utilities.LOG.warn("Réglages illisibles, valeurs de départ gardées : {}", e.toString()); }
    }
}
