package fr.scaddons.utilities;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Le son des jukebox : un seul fil pour tous, une tranche toutes les 20 ms. Le fil du serveur dit qui écoute et d'où (Photo) ; aucune classe du vocal ici. */
public final class Diffuseur {
    private Diffuseur() { }
    /** Début des identifiants de nos canaux dans le vocal : le jeu du joueur reconnaît la musique, et sait de quel jukebox elle vient. */
    public static final long MARQUE = 0x4A554B45424F5831L; static final int ETAGES = 8;
    /** Un jukebox qui ne donne plus de nouvelles (serveur en pause, vaisseau déchargé) se tait. */
    static final long SILENCE = 1_000_000_000L, OUBLI = 60_000_000_000L;
    /** Numéro du canal : 63 bits du jukebox, puis « libre ». */
    public static UUID canal(long jukebox, boolean libre) { return new UUID(MARQUE, jukebox << 1 | (libre ? 1 : 0)); }
    public static long cle(long jukebox) { return jukebox & Long.MAX_VALUE; }

    /** Un joueur qui entend, le haut-parleur qui lui parle, et si une paroi les sépare. */
    public record Auditeur(UUID qui, Vec3 ou, boolean etouffe, net.minecraft.core.BlockPos bloc) { public Auditeur(UUID qui, Vec3 ou, boolean etouffe) { this(qui, ou, etouffe, net.minecraft.core.BlockPos.ZERO); } }
    /** Photo d'un tick, jamais modifiée. */
    public record Photo(ServerLevel niveau, List<Auditeur> auditeurs, double portee, double volume, boolean libre, long quand) { }
    /** Ce que le vocal sait faire. */
    interface Sortie extends AutoCloseable { byte[] coder(short[] son, boolean etouffe); void envoyer(Auditeur a, Photo p, byte[] son); void garder(Set<UUID> auditeurs); void finir(); @Override void close(); }
    interface Fabrique { Sortie ouvrir(long jukebox); }
    /** Posée par le vocal quand il démarre ; null : pas de vocal. */
    public static volatile Fabrique vocal;

    static final class Poste implements AutoCloseable {
        final long jukebox; volatile Lecture lecture; volatile Photo photo; private Sortie sortie; private Fabrique de; private boolean ouvert = true, muet = true; private final Etouffoir etouffoir = new Etouffoir(); private Set<UUID> connus = Set.of();
        Poste(long j) { jukebox = j; }
        /** Une tranche. */
        synchronized void tic() {
            Lecture l = lecture; Photo p = photo; Fabrique f = vocal; if (!ouvert) return; long age = p == null ? 0 : System.nanoTime() - p.quand; if (age > OUBLI) { close(); return; } if (l == null || p == null || f == null || age > SILENCE) { taire(); return; } short[] t = l.trame(); if (t == null) { taire(); return; } if (p.auditeurs.isEmpty()) { taire(); return; }
            if (sortie == null || de != f) { if (sortie != null) fermer(); sortie = f.ouvrir(jukebox); de = f; } if (sortie == null) return; float v = (float) (p.volume * p.volume); short[] s = new short[t.length]; for (int i = 0; i < s.length; i++) s[i] = (short) (t[i] * v);
            byte[] clair = null, sourd = null; Set<UUID> ici = new HashSet<>(); for (Auditeur a : p.auditeurs) ici.add(a.qui); if (!ici.equals(connus)) { connus = ici; sortie.garder(ici); }
            for (Auditeur a : p.auditeurs) { byte[] o = a.etouffe ? sourd == null ? sourd = sortie.coder(etouffoir.passer(s), true) : sourd : clair == null ? clair = sortie.coder(s, false) : clair; if (o != null) sortie.envoyer(a, p, o); } muet = false;
        }
        boolean vivant() { return POSTES.contains(this); }
        private void taire() { if (muet) return; muet = true; etouffoir.oublier(); if (sortie != null) sortie.finir(); }
        private void fermer() { taire(); try { sortie.close(); } catch (RuntimeException e) { Sono.LOG.warn("Jukebox, fermeture : {}", e.toString()); } sortie = null; connus = Set.of(); }
        @Override public void close() { POSTES.remove(this); Lecture l = lecture; lecture = null; if (l != null) l.close(); synchronized (this) { ouvert = false; if (sortie != null) fermer(); } }
    }
    /** Le son derrière une paroi : les aigus s'en vont, le reste baisse. */
    public static final class Etouffoir {
        private float a, b; private static final float K = (float) (1 - Math.exp(-2 * Math.PI * 420 / 48000));
        public short[] passer(short[] s) { short[] r = new short[s.length]; for (int i = 0; i < s.length; i++) { a += K * (s[i] - a); b += K * (a - b); r[i] = (short) (b * .6F); } return r; }
        public void oublier() { a = b = 0; }
    }

    private static final Set<Poste> POSTES = ConcurrentHashMap.newKeySet(); private static Thread fil;
    static int nombre() { return POSTES.size(); }
    /** null : le serveur a déjà assez de jukebox qui jouent. */
    static synchronized Poste ouvrir(long jukebox, int max) {
        if (POSTES.size() >= max) return null; Poste p = new Poste(jukebox); POSTES.add(p); if (fil == null || !fil.isAlive()) fil = Thread.ofPlatform().daemon().name("Jukebox, son").start(Diffuseur::tourner); return p;
    }
    static void toutFermer() { List.copyOf(POSTES).forEach(Poste::close); }
    private static void tourner() {
        long suite = System.nanoTime(); final long pas = 20_000_000L;
        while (true) {
            if (POSTES.isEmpty()) synchronized (Diffuseur.class) { if (POSTES.isEmpty()) { fil = null; return; } }
            for (Poste p : POSTES) try { p.tic(); } catch (RuntimeException | LinkageError e) { Sono.LOG.warn("Jukebox, son : {}", e.toString()); p.close(); }
            suite += pas; long n = System.nanoTime(); if (n - suite > ETAGES * pas) suite = n; else while ((n = System.nanoTime()) < suite) LockSupport.parkNanos(suite - n);
        }
    }

    /** Le haut-parleur que ce point entend : le plus proche de la même pièce, sinon le plus proche ; -1 hors de portée. */
    static int entendu(List<Vec3> ou, boolean[] memePiece, Vec3 oreille, double portee) {
        int k = -1; double d = 0; for (int i = 0; i < ou.size(); i++) { double e = ou.get(i).distanceToSqr(oreille); if (e > portee * portee) continue; if (k < 0 || memePiece[i] && !memePiece[k] || memePiece[i] == memePiece[k] && e < d) { k = i; d = e; } } return k;
    }
}
