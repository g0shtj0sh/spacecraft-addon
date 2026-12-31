package fr.scaddons.horizon.lointain;

import fr.scaddons.horizon.Horizon;
import fr.scaddons.horizon.ReglagesServeur;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;

/**
 * Le jeu d'abord : les fabrications de terrain lointain passent toutes par cette file, qui n'en laisse partir que
 * quelques-unes à la fois et plus aucune quand les ticks montent. La pause de Distant Horizons ne lit pas les ticks d'un
 * serveur dédié. Une demande qui attend ne coûte rien : ni Distant Horizons ni le client n'ont de délai limite dessus.
 */
final class Frein {
    /** Un tick en cours depuis plus longtemps que cela bloque les départs, sans attendre sa fin. */
    private static final long TICK_BLOQUE_NS = 150_000_000L;
    /** Reprise sous cette part du seuil, pour ne pas osciller autour. */
    private static final double REPRISE = 0.75;
    /** Poids d'un tick dans la moyenne : réaction en une demi-seconde environ. */
    private static final double POIDS = 0.1;

    private record Tache(Object proprietaire, Supplier<CompletableFuture<Void>> travail, CompletableFuture<Void> resultat) {
    }

    private static final Object VERROU = new Object();
    private static final ArrayDeque<Tache> FILE = new ArrayDeque<>();
    /** Relief grossier : servi à tour de rôle avec les chunks complets, sinon l'un ferait attendre l'autre. */
    private static final ArrayDeque<Tache> FILE_GROSSIER = new ArrayDeque<>();
    private static boolean tourGrossier;
    private static int enCours;
    /** Lance les tâches ; un fil neuf par monde, car Distant Horizons lui attache des références au niveau. */
    private static ExecutorService lanceur;

    private static volatile long debutTick;
    private static volatile double moyenneMs;
    private static volatile boolean pause;

    private Frein() {
    }

    static void demarrer() {
        synchronized (VERROU) {
            if (lanceur != null) return;
            lanceur = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "Horizon-lointain");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });
            enCours = 0;
            moyenneMs = 0;
            pause = false;
        }
    }

    static void arreter() {
        ExecutorService ancien;
        synchronized (VERROU) {
            ancien = lanceur;
            lanceur = null;
        }
        if (ancien != null) ancien.shutdownNow();
        annuler(null);
        debutTick = 0;
    }

    static void debutTick() {
        debutTick = System.nanoTime();
    }

    static void finTick() {
        long debut = debutTick;
        debutTick = 0;
        if (debut == 0) return;
        double ms = (System.nanoTime() - debut) / 1e6;
        moyenneMs += (ms - moyenneMs) * POIDS;
        double seuil = ReglagesServeur.get().lointainSeuilMs;
        if (pause ? moyenneMs < seuil * REPRISE : moyenneMs > seuil) pause = !pause;
        if (!pause) reveiller();
    }

    static boolean enPause() {
        return pause;
    }

    static double moyenneMs() {
        return moyenneMs;
    }

    static int enAttente() {
        synchronized (VERROU) {
            return FILE.size() + FILE_GROSSIER.size();
        }
    }

    /** Lance {@code travail} dès que possible. Le résultat est annulé si le monde ferme avant. */
    static CompletableFuture<Void> demander(Object proprietaire, boolean grossier, Supplier<CompletableFuture<Void>> travail) {
        CompletableFuture<Void> resultat = new CompletableFuture<>();
        synchronized (VERROU) {
            if (lanceur == null) {
                resultat.completeExceptionally(new CancellationException("monde fermé"));
                return resultat;
            }
            (grossier ? FILE_GROSSIER : FILE).add(new Tache(proprietaire, travail, resultat));
        }
        reveiller();
        return resultat;
    }

    /** Abandonne ce qui attend encore pour {@code proprietaire} ({@code null} : tout). */
    static void annuler(Object proprietaire) {
        List<Tache> abandonnees = new ArrayList<>();
        synchronized (VERROU) {
            for (ArrayDeque<Tache> file : List.of(FILE_GROSSIER, FILE)) {
                file.removeIf(t -> {
                    boolean oui = proprietaire == null || t.proprietaire == proprietaire;
                    if (oui) abandonnees.add(t);
                    return oui;
                });
            }
        }
        for (Tache t : abandonnees) t.resultat.completeExceptionally(new CancellationException("monde fermé"));
    }

    private static void reveiller() {
        synchronized (VERROU) {
            if (lanceur == null || FILE.isEmpty() && FILE_GROSSIER.isEmpty()) return;
            try {
                lanceur.execute(Frein::pomper);
            } catch (RejectedExecutionException fermeture) {
                // Le monde ferme : arreter() annule la file.
            }
        }
    }

    private static boolean peutPartir() {
        long debut = debutTick;
        return !pause && (debut == 0 || System.nanoTime() - debut < TICK_BLOQUE_NS);
    }

    private static void pomper() {
        while (peutPartir()) {
            Tache t;
            ExecutorService mien;
            synchronized (VERROU) {
                mien = lanceur;
                if (mien == null || enCours >= Lointain.fils()) return;
                tourGrossier = !tourGrossier;
                t = (FILE.isEmpty() || tourGrossier && !FILE_GROSSIER.isEmpty() ? FILE_GROSSIER : FILE).poll();
                if (t == null) return;
                enCours++;
            }
            CompletableFuture<Void> f;
            try {
                f = t.travail.get();
            } catch (Throwable e) {
                f = CompletableFuture.failedFuture(e);
            }
            f.whenComplete((rien, erreur) -> {
                synchronized (VERROU) {
                    // Une tâche d'un monde fermé ne compte pas dans le suivant.
                    if (lanceur == mien) enCours--;
                }
                try {
                    if (erreur != null) t.resultat.completeExceptionally(erreur);
                    else t.resultat.complete(null);
                } catch (Throwable e) {
                    Horizon.LOG.warn("Terrain lointain : suite d'une tâche en erreur", e);
                }
                reveiller();
            });
        }
    }
}
