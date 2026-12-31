package fr.scaddons.horizon.lointain;

import fr.scaddons.horizon.Horizon;
import fr.scaddons.horizon.ReglagesServeur;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Terrain lointain jamais visité, sur Terre et dans l'espace, fabriqué par le serveur pour Distant Horizons. Aucun chunk
 * n'est écrit dans le monde ; les clients n'ont besoin que de Distant Horizons. Cette classe ne cite aucune classe de
 * Distant Horizons : sans lui, rien n'est chargé et Horizon marche comme avant.
 */
public final class Lointain {
    /** Classes internes de Distant Horizons utilisées : vérifiées sur ces versions seulement. */
    private static final List<String> VERSIONS_DH = List.of("3.4.1", "3.5.0");
    /** Au-delà, la fabrication se coupe seule jusqu'à /horizon lointain on ou au redémarrage. */
    private static final int ERREURS_MAX = 5;

    static final LongAdder CHUNKS_TERRE = new LongAdder();
    static final LongAdder CHUNKS_ESPACE = new LongAdder();
    static final LongAdder CHUNKS_RELUS = new LongAdder();
    /** Relief grossier : cases fabriquées, et chunks qu'elles couvrent. */
    static final LongAdder CASES_GROSSIER = new LongAdder();
    static final LongAdder CHUNKS_GROSSIER = new LongAdder();
    static final LongAdder NANOS_GROSSIER = new LongAdder();
    static final LongAdder NANOS_TERRE = new LongAdder();
    static final LongAdder NANOS_ESPACE = new LongAdder();
    private static final AtomicInteger ERREURS = new AtomicInteger();

    private static boolean branche;
    private static String absence = "Distant Horizons absent";
    private static volatile boolean coupe;
    private static volatile boolean dedie = true;

    private Lointain() {
    }

    public static void initialiser() {
        var dh = FabricLoader.getInstance().getModContainer("distanthorizons");
        if (dh.isEmpty()) return;
        String version = dh.get().getMetadata().getVersion().getFriendlyString();
        if (VERSIONS_DH.stream().noneMatch(v -> version.equals(v) || version.startsWith(v + "-") || version.startsWith(v + "+"))) {
            absence = "Distant Horizons " + version + " non pris en charge (attendu : " + String.join(" ou ", VERSIONS_DH) + ")";
            Horizon.LOG.warn("Terrain lointain laissé à Distant Horizons : {}", absence);
            return;
        }
        try {
            BranchementDh.brancher();
        } catch (Throwable e) {
            absence = "branchement impossible sur Distant Horizons";
            Horizon.LOG.error("Terrain lointain laissé à Distant Horizons", e);
            return;
        }
        branche = true;
        ServerLifecycleEvents.SERVER_STARTING.register(s -> {
            coupe = false;
            ERREURS.set(0);
            dedie = s.isDedicatedServer();
            Frein.demarrer();
        });
        // Sur un serveur dédié, Distant Horizons lit son fichier de réglages pendant le démarrage : pas avant.
        ServerLifecycleEvents.SERVER_STARTED.register(s -> appliquer());
        ServerTickEvents.START_SERVER_TICK.register(s -> Frein.debutTick());
        ServerTickEvents.END_SERVER_TICK.register(s -> Frein.finTick());
        // Serveur dédié : plus espacé, chaque envoi part aussi chez les joueurs proches, dont le paysage se corrige déjà seul.
        ServerLifecycleEvents.SERVER_STARTING.register(s -> Changements.serveur = s.isDedicatedServer()
            ? new Changements(60, 300, RelaisDh::duServeur) : new Changements(40, 200, RelaisDh::duServeur));
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (Changements.serveur != null) Changements.serveur.tick();
        });
        ServerChunkEvents.CHUNK_UNLOAD.register((niveau, chunk) -> {
            if (Changements.serveur != null) Changements.serveur.decharger(chunk);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> Changements.serveur = null);
        // Avant la fermeture des niveaux : Distant Horizons attend ses tâches en cours.
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> Frein.arreter());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            Frein.arreter();
            BranchementDh.rendreReglages();
        });
    }

    /** Distant Horizons présent, dans une version connue. */
    public static boolean branche() {
        return branche;
    }

    static boolean actif() {
        return ReglagesServeur.get().lointain && !coupe;
    }

    /**
     * Fabrications à la fois. En solo, la machine n'a qu'un joueur, qui a choisi le nombre de fils de Distant Horizons ; un
     * serveur garde son réglage prudent.
     */
    static int fils() {
        return dedie ? ReglagesServeur.get().lointainFils : BranchementDh.filsSolo();
    }

    static void compter(boolean espace, byte detail, long nanos) {
        long cote = (long) SectionEspace.COTE << detail;
        if (detail > 0) CASES_GROSSIER.increment();
        (detail > 0 ? CHUNKS_GROSSIER : espace ? CHUNKS_ESPACE : CHUNKS_TERRE).add(cote * cote);
        (detail > 0 ? NANOS_GROSSIER : espace ? NANOS_ESPACE : NANOS_TERRE).add(nanos);
    }

    /** À appeler après tout changement de réglage. */
    public static void appliquer() {
        if (!branche) return;
        try {
            BranchementDh.appliquer(actif());
        } catch (Throwable e) {
            Horizon.LOG.error("Terrain lointain : réglages de Distant Horizons non appliqués", e);
        }
    }

    public static void regler(boolean oui) {
        ReglagesServeur.get().lointain = oui;
        coupe = false;
        ERREURS.set(0);
        appliquer();
    }

    static void erreur(String ou, Throwable e) {
        int n = ERREURS.incrementAndGet();
        if (n <= ERREURS_MAX) Horizon.LOG.error("Terrain lointain, erreur {} sur {} ({})", n, ERREURS_MAX, ou, e);
        if (n == ERREURS_MAX) {
            coupe = true;
            Horizon.LOG.error("Terrain lointain coupé après {} erreurs. Le jeu continue ; /horizon lointain on pour réessayer.", n);
            appliquer();
        }
    }

    public static String etat() {
        if (!branche) return "Terrain lointain : inactif, " + absence;
        ReglagesServeur r = ReglagesServeur.get();
        String mode = coupe ? "coupé après " + ERREURS_MAX + " erreurs (voir le journal)" : !r.lointain ? "coupé"
            : Frein.enPause() ? "en pause, le serveur est chargé" : "actif";
        return String.format("Terrain lointain : %s. Ticks %.1f ms (pause au-dessus de %d ms), %d tâche(s) à la fois, rayon %d chunks, %d en attente.%n"
                + "Fabriqués depuis le démarrage : Terre %d chunks (%.1f ms chacun), espace %d (%.1f ms), dont relus du monde %d.%n"
                + "Relief grossier : %d case(s), %d chunks couverts (%.0f ms par case). Erreurs : %d.",
            mode, Frein.moyenneMs(), r.lointainSeuilMs, fils(), r.lointainRayon, Frein.enAttente(),
            CHUNKS_TERRE.sum(), msParChunk(NANOS_TERRE, CHUNKS_TERRE), CHUNKS_ESPACE.sum(), msParChunk(NANOS_ESPACE, CHUNKS_ESPACE),
            CHUNKS_RELUS.sum(), CASES_GROSSIER.sum(), CHUNKS_GROSSIER.sum(), msParChunk(NANOS_GROSSIER, CASES_GROSSIER), ERREURS.get());
    }

    private static double msParChunk(LongAdder nanos, LongAdder chunks) {
        long n = chunks.sum();
        return n == 0 ? 0 : nanos.sum() / 1e6 / n;
    }
}
