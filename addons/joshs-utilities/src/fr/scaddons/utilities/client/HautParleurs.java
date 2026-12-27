package fr.scaddons.utilities.client;

import fr.scaddons.utilities.*;
import io.github.jaredmdobson.concentus.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.LockSupport;
import org.lwjgl.openal.*;

/** Joue les morceaux YouTube à leur place dans le monde : un seul fil, une tranche de 20 ms à la fois, dans une sortie à part de celle du jeu. Aucune classe de Minecraft ici ; SonYoutube pose les ordres. */
final class HautParleurs {
    private HautParleurs() { }
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(Utilities.ID);
    private static final int TAMPONS = 8, ECART = 120, SAUT = 1000;
    /** Ce que le jeu demande, relu à chaque tranche. cible : le moment voulu en millisecondes, à l'instant quand. */
    record Ordre(double x, double y, double z, float portee, float force, boolean etouffe, boolean marche, long cible, long quand) { long ici() { return marche ? cible + (System.nanoTime() - quand) / 1_000_000L : cible; } }
    /** L'oreille : la caméra du joueur. */
    record Oreille(double x, double y, double z, float ax, float ay, float az, float hx, float hy, float hz) { }
    static volatile Oreille oreille = new Oreille(0, 0, 0, 0, 0, -1, 0, 1, 0); static volatile String sortie = ""; static volatile boolean relief;

    static final class Voix {
        final long jukebox; private final Webm webm; volatile Ordre ordre; volatile boolean finie; volatile long tete = -1, sauts; private int suivant = -1, source, departs; private final int[] tous = new int[TAMPONS], libres = new int[TAMPONS]; private int nLibres; private final OpusDecoder decodeur; private final Diffuseur.Etouffoir etouffoir = new Diffuseur.Etouffoir(); private float etouffe, gain; private long decale; private final short[] brut = new short[5760];
        Voix(long j, Webm w, Ordre o) { jukebox = j; webm = w; ordre = o; try { decodeur = new OpusDecoder(48000, 1); } catch (OpusException e) { throw new IllegalStateException(e); } }
        private void ouvrir() { source = AL10.alGenSources(); for (int i = 0; i < TAMPONS; i++) libres[i] = tous[i] = AL10.alGenBuffers(); nLibres = TAMPONS; suivant = -1; gain = 0; AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 1); AL10.alSourcef(source, AL10.AL_GAIN, 0); }
        private void fermer() { if (source == 0) return; vider(); AL10.alDeleteSources(source); for (int b : tous) AL10.alDeleteBuffers(b); source = 0; nLibres = 0; }
        /** Reprend tous les tampons, même ceux qui n'ont jamais joué. */
        private void vider() { AL10.alSourceStop(source); AL10.alSourcei(source, AL10.AL_BUFFER, 0); System.arraycopy(tous, 0, libres, 0, TAMPONS); nLibres = TAMPONS; }
        private void caler(long ms) { vider(); suivant = webm.trouver((int) Math.clamp(ms, 0, Integer.MAX_VALUE)); decodeur.resetState(); etouffoir.oublier(); gain = 0; decale = 0; AL10.alSourcef(source, AL10.AL_GAIN, 0); }
        /** Une tranche. */
        private void tic() {
            Ordre o = ordre; if (source == 0) ouvrir(); long t = System.nanoTime(), cible = o.ici(); if (!o.marche || finie) { if (suivant >= 0) { vider(); suivant = -1; tete = -1; } finie = finie && cible >= webm.duree() - 500; return; }
            int n = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED); while (n-- > 0) libres[nLibres++] = AL10.alSourceUnqueueBuffers(source); if (suivant < 0) { departs = 5; caler(cible); }
            int file = TAMPONS - nLibres; long ici = suivant < webm.paquets() ? webm.moment(suivant) - 20L * file : webm.duree(), ecart = Math.abs(ici - cible); tete = ici;
            // Un petit écart qui dure une seconde, ou un grand : on se recale sur l'instant du serveur.
            if (suivant < webm.paquets()) { if (ecart <= ECART) decale = 0; else if (decale == 0) decale = t; if (ecart > SAUT || decale != 0 && t - decale > 1_000_000_000L) { sauts++; caler(cible); } }
            while (nLibres > 0 && suivant < webm.paquets()) { short[] s = trame(o); if (s == null) continue; ShortBuffer b = vrac(s.length).put(s).flip(); int k = libres[--nLibres]; AL10.alBufferData(k, AL10.AL_FORMAT_MONO16, b, 48000); AL10.alSourceQueueBuffers(source, k); }
            // Au départ, les premières tranches coûtent plus cher : si l'instant est passé pendant ce temps, on repart au bon endroit avant le premier son.
            if (departs > 0) { if (Math.abs((suivant < webm.paquets() ? webm.moment(suivant) - 20L * (TAMPONS - nLibres) : webm.duree()) - o.ici()) > 30 && --departs > 0) { caler(o.ici()); return; } departs = 0; }
            float but = o.force * MaMusique.video(jukebox); gain = but > gain ? Math.min(but, gain + .08F) : Math.max(but, gain - .08F); AL10.alSourcef(source, AL10.AL_GAIN, gain); AL10.alSource3f(source, AL10.AL_POSITION, (float) (o.x - oreille.x), (float) (o.y - oreille.y), (float) (o.z - oreille.z)); AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, o.portee); AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, o.portee / 2);      // comme les MP3 dans le vocal : plein jusqu'à la moitié de la portée, puis rien au bout
            if (nLibres < TAMPONS && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) AL10.alSourcePlay(source); if (suivant >= webm.paquets() && nLibres == TAMPONS) finie = true;
        }
        /** Le paquet suivant, étouffé s'il le faut, sans claquement au passage d'une pièce à l'autre. null : paquet abîmé, sauté. */
        private short[] trame(Ordre o) {
            byte[] p = webm.paquet(suivant++); int n; try { n = decodeur.decode(p, 0, p.length, brut, 0, brut.length, false); } catch (OpusException | RuntimeException e) { return null; } if (n <= 0) return null; short[] s = Arrays.copyOf(brut, n), e = etouffoir.passer(s); float but = o.etouffe ? 1 : 0, pas = 1F / n; for (int i = 0; i < n; i++) { etouffe = etouffe < but ? Math.min(but, etouffe + pas) : Math.max(but, etouffe - pas); s[i] = (short) (s[i] + (e[i] - s[i]) * etouffe); } MaMusique.niveau(jukebox, s); return s;
        }
    }

    /** Un seul tampon hors du tas, réutilisé : OpenAL recopie aussitôt. */
    private static ShortBuffer vrac; private static ShortBuffer vrac(int n) { if (vrac == null || vrac.capacity() < n) vrac = ByteBuffer.allocateDirect(2 * Math.max(n, 5760)).order(ByteOrder.nativeOrder()).asShortBuffer(); return vrac.clear(); }
    private static final Map<Long, Voix> VOIX = new ConcurrentHashMap<>(); private static Thread fil; private static long appareil, contexte; private static String ouverte; private static boolean avecRelief; static volatile String panne = "";
    static Voix voix(long jukebox) { return VOIX.get(jukebox); }
    static synchronized Voix jouer(long jukebox, Webm w, Ordre o) { Voix v = new Voix(jukebox, w, o); VOIX.put(jukebox, v); if (fil == null || !fil.isAlive()) fil = Thread.ofPlatform().daemon().name("Jukebox, haut-parleurs").start(HautParleurs::tourner); return v; }
    static void taire(long jukebox) { VOIX.remove(jukebox); }

    private static void tourner() {
        List<Voix> ouvertes = new ArrayList<>(); long suite = System.nanoTime(), regard = suite, vide = 0; int rates = 0;
        try {
            while (true) {
                long t = System.nanoTime(); synchronized (HautParleurs.class) { if (!VOIX.isEmpty()) vide = 0; else if (vide == 0) vide = t; else if (t - vide > 10_000_000_000L) { fil = null; return; } }
                try {
                    // Casque débranché, autre sortie choisie dans les options : on rouvre au bon endroit, chaque voix reprend à l'instant du serveur.
                    if (contexte != 0 && t - regard > 2_000_000_000L) { regard = t; if (!defaut().equals(ouverte) || relief != avecRelief || ALC10.alcGetInteger(appareil, EXTDisconnect.ALC_CONNECTED) == 0) fermerSortie(ouvertes); }
                    if (contexte == 0) ouvrirSortie(); for (Voix v : List.copyOf(ouvertes)) if (VOIX.get(v.jukebox) != v) { v.fermer(); ouvertes.remove(v); }
                    Oreille o = oreille; AL10.alListenerfv(AL10.AL_ORIENTATION, new float[]{o.ax, o.ay, o.az, o.hx, o.hy, o.hz}); for (Voix v : VOIX.values()) { if (!ouvertes.contains(v)) ouvertes.add(v); v.tic(); } if (rates > 0 && AL10.alGetError() == AL10.AL_NO_ERROR) { rates = 0; panne = ""; }
                } catch (RuntimeException | LinkageError e) { panne = e.toString(); if (rates++ == 0) LOG.warn("Jukebox, sortie du son : {}", panne); try { fermerSortie(ouvertes); } catch (RuntimeException | LinkageError x) { contexte = appareil = 0; } LockSupport.parkNanos(2_000_000_000L); }
                suite += 20_000_000L; t = System.nanoTime(); if (t - suite > 200_000_000L) suite = t; else LockSupport.parkNanos(suite - t);
            }
        } finally { try { fermerSortie(ouvertes); } catch (RuntimeException | LinkageError e) { /* déjà partie */ } }
    }
    private static String defaut() { if (!sortie.isEmpty()) return sortie; String s = ALC10.alcGetString(0, ALC11.ALC_DEFAULT_ALL_DEVICES_SPECIFIER); return s == null ? "" : s; }
    private static void ouvrirSortie() {
        String d = defaut(); boolean r = relief; appareil = ALC10.alcOpenDevice(d.isEmpty() ? null : d); if (appareil == 0) appareil = ALC10.alcOpenDevice((ByteBuffer) null); if (appareil == 0) throw new IllegalStateException("aucune sortie de son"); ALCCapabilities c = ALC.createCapabilities(appareil); if (!c.ALC_EXT_thread_local_context) { ALC10.alcCloseDevice(appareil); appareil = 0; throw new IllegalStateException("OpenAL trop ancien"); }
        contexte = ALC10.alcCreateContext(appareil, c.ALC_SOFT_HRTF ? new int[]{SOFTHRTF.ALC_HRTF_SOFT, r ? 1 : 0, 0} : new int[]{0}); if (contexte == 0) { ALC10.alcCloseDevice(appareil); appareil = 0; throw new IllegalStateException("pas de contexte OpenAL"); }
        // Contexte de ce fil seulement : celui du jeu et celui du vocal ne changent pas.
        EXTThreadLocalContext.alcSetThreadContext(contexte); AL.createCapabilities(c); AL10.alDistanceModel(AL11.AL_LINEAR_DISTANCE_CLAMPED); ouverte = d; avecRelief = r;
    }
    private static void fermerSortie(List<Voix> l) { if (contexte == 0) return; for (Voix v : l) { v.fermer(); v.suivant = -1; } l.clear(); EXTThreadLocalContext.alcSetThreadContext(0); AL.setCurrentThread(null); ALC10.alcDestroyContext(contexte); ALC10.alcCloseDevice(appareil); contexte = appareil = 0; }
}
