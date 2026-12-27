package fr.scaddons.utilities.client;

import com.spacecraft.ship.ShipEntity;
import fr.scaddons.utilities.*;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Les morceaux YouTube des jukebox, chez ce joueur : le serveur dit lequel, où il en est et d'où il sort ; le jeu va chercher le son (Extracteur) et le joue à cet endroit (HautParleurs). Rien ne part sur internet avant un oui (Question). */
public final class SonYoutube {
    private SonYoutube() { }
    static final Outils.Machine MACHINE = Outils.machine(); /** Existe-t-il un outil officiel pour cet ordinateur ? */ static final boolean POSSIBLE = MACHINE != null;
    private static final long SILENCE = 3_000_000_000L, GARDE = 60_000_000_000L; private static final int ENSEMBLE = 4;
    private static final class Ecoute { JukeboxEnvois.Son son; long recu, dit; int etat = -1; Extracteur.Travail travail; HautParleurs.Voix voix; CompletableFuture<Webm> lu; }
    private static final Map<Long, Ecoute> ECOUTES = new LinkedHashMap<>(); static Extracteur extracteur; private static JukeboxEnvois.Son attend; private static long attendu, posee, ditAttente; private static boolean occupe;

    static void initialiser() {
        ClientPlayNetworking.registerGlobalReceiver(JukeboxEnvois.Son.TYPE, (p, c) -> recevoir(p)); ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> c.execute(SonYoutube::quitter)); ClientLifecycleEvents.CLIENT_STOPPING.register(c -> { quitter(); if (extracteur != null) extracteur.fermer(); }); ClientTickEvents.END_CLIENT_TICK.register(SonYoutube::tic);
    }
    private static Extracteur extracteur() { if (extracteur == null) extracteur = new Extracteur(FabricLoader.getInstance().getGameDir().resolve(Utilities.ID + "-youtube"), MACHINE); return extracteur; }
    private static void quitter() { for (long j : List.copyOf(ECOUTES.keySet())) oublier(j); attend = null; if (extracteur != null) extracteur.arreter(); }
    private static void oublier(long j) { ECOUTES.remove(j); HautParleurs.taire(j); }

    private static void recevoir(JukeboxEnvois.Son p) {
        long t = System.nanoTime(), j = p.jukebox(); boolean suite = Youtube.valable(p.suite()) && POSSIBLE && MaMusique.voir(j);
        if (p.ref().isEmpty()) { if (suite) extracteur().demander(p.suite(), false); else { oublier(j); if (attend != null && attend.jukebox() == j) attend = null; } return; } if (!Youtube.valable(p.ref())) return; MaMusique.entendre(j); if (!POSSIBLE) return;
        if (MaMusique.demander(j)) { if (attend == null || t - attendu > SILENCE) posee = t; if (attend == null || attend.jukebox() == j || t - attendu > SILENCE) { attend = p; attendu = t; } return; } if (!MaMusique.voir(j)) { oublier(j); return; }
        Ecoute e = ECOUTES.get(j); if (e == null) { if (ECOUTES.size() >= ENSEMBLE) return; ECOUTES.put(j, e = new Ecoute()); } if (e.son == null || e.son.essai() != p.essai() || !e.son.ref().equals(p.ref())) { HautParleurs.taire(j); e.voix = null; e.lu = null; e.travail = null; e.etat = -1; e.dit = 0; } e.son = p; e.recu = t; if (suite && e.voix != null) extracteur().demander(p.suite(), false);
    }
    /** Le morceau pour lequel la question se pose en ce moment, sinon null. */
    static JukeboxEnvois.Son question() { return attend != null && System.nanoTime() - attendu < SILENCE && MaMusique.demander(attend.jukebox()) ? attend : null; }
    /** Ce que l'écran du jukebox dit à ce joueur : -2 rien, -1 en préparation, sinon le téléchargement des outils en pour cent. */
    static int preparation(long j) { Ecoute e = ECOUTES.get(j); return e == null || e.voix != null || e.etat != Youtube.PREPARE ? -2 : extracteur().outils.pourcent; }

    private static void tic(Minecraft c) {
        long t = System.nanoTime(); var q = question(); if (q == null) attend = null;
        // Une minute pour répondre : le serveur attend ce joueur avant de dire que personne ne peut lire le morceau.
        else if (t - posee < GARDE && t - ditAttente > 2_000_000_000L) { ditAttente = t; envoyer(q, Youtube.PREPARE, 0, "", List.of()); }
        if (ECOUTES.isEmpty()) { if (occupe) { occupe = false; extracteur().arreter(); } return; } if (c.level == null || c.player == null) { quitter(); return; } occupe = true;
        var cam = c.gameRenderer.mainCamera(); Vec3 o = cam.position(); var a = cam.forwardVector(); var h = cam.upVector(); HautParleurs.oreille = new HautParleurs.Oreille(o.x, o.y, o.z, a.x(), a.y(), a.z(), h.x(), h.y(), h.z()); String s = c.options.soundDevice().get(); HautParleurs.sortie = s == null ? "" : s; HautParleurs.relief = c.options.directionalAudio().get(); float maitre = c.options.getSoundSourceVolume(SoundSource.MASTER);
        for (long j : List.copyOf(ECOUTES.keySet())) { Ecoute e = ECOUTES.get(j); if (t - e.recu > SILENCE && !c.isPaused() || !MaMusique.voir(j)) oublier(j); else suivre(c, e, t, maitre); }
    }
    private static void suivre(Minecraft c, Ecoute e, long t, float maitre) {
        var p = e.son; if (e.travail == null) e.travail = extracteur().demander(p.ref(), true); var w = e.travail; int etat = Youtube.PREPARE; if (w == null) return;
        switch (w.etat) {
            case REFUS -> etat = Youtube.REFUS; case PANNE -> etat = Youtube.PANNE;
            case PRET -> {
                if (Youtube.liste(p.ref())) break; if (e.lu == null) e.lu = CompletableFuture.supplyAsync(() -> { try { return new Webm(Files.readAllBytes(w.fichier)); } catch (IOException | RuntimeException x) { throw new CompletionException(x); } });
                if (e.lu.isCompletedExceptionally()) etat = Youtube.PANNE; else if (e.lu.isDone()) { var ordre = ordre(c, e, maitre); if (e.voix == null) e.voix = HautParleurs.jouer(p.jukebox(), e.lu.join(), ordre); else e.voix.ordre = ordre; etat = !HautParleurs.panne.isEmpty() ? Youtube.PANNE : e.voix.finie ? Youtube.FINI : Youtube.JOUE; }
            } default -> { }
        }
        if (etat != e.etat && t - e.dit > 300_000_000L || t - e.dit > 2_000_000_000L) { e.etat = etat; e.dit = t; envoyer(p, etat, w.duree > 0 ? w.duree : e.voix != null ? e.lu.join().duree() / 1000 : 0, w.titre, w.liste); }
    }
    private static HautParleurs.Ordre ordre(Minecraft c, Ecoute e, float maitre) {
        var p = e.son; Vec3 o = p.ou(); if (p.vaisseau() >= 0) { ShipEntity v = Effets.vaisseau(p.vaisseau()); if (v != null) o = Effets.pose(v, 1).toWorld(Vec3.atCenterOf(p.bloc())); } return new HautParleurs.Ordre(o.x, o.y, o.z, p.portee(), p.volume() * p.volume() * maitre, p.etouffe(), p.marche() && !c.isPaused(), p.position(), e.recu);
    }
    private static void envoyer(JukeboxEnvois.Son p, int etat, int duree, String titre, List<String> liste) { if (ClientPlayNetworking.canSend(JukeboxEnvois.Vu.TYPE)) ClientPlayNetworking.send(new JukeboxEnvois.Vu(p.jukebox(), p.essai(), (byte) etat, duree, titre, liste)); }
}
