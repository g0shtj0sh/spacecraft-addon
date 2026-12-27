package fr.scaddons.utilities;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;

/** Ce que le fil du serveur dit au fil du vocal (Vocal) : qui tient un micro, et où sont les haut-parleurs. Aucune classe du vocal ici : le mod marche sans lui. */
public final class Sono {
    private Sono() { }
    static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(Utilities.ID);
    /** Celui qui parle et ses voisins n'entendent pas la sono : ils ont déjà la vraie voix. */
    public static final double VOISINS = 10;
    /** Le vocal tourne-t-il sur ce serveur ? Posé par Vocal. */
    public static volatile boolean vocal;
    /** Un micro par joueur. */
    public static final Map<UUID, Emission> EMISSIONS = new ConcurrentHashMap<>();
    /** Un haut-parleur, place dans le monde. */
    public record Pavillon(UUID id, Vec3 ou) { }
    /** Photo d'un tick, jamais modifiée. */
    public record Photo(Vec3 parleur, List<Pavillon> pavillons, double portee, int effet) { }

    public static final class Emission implements AutoCloseable {
        public final ServerPlayer porteur; public final UUID qui; public final ServerLevel niveau;
        /** null : muette. */
        public volatile Photo photo;
        /** Dernière voix relayée et dernière voix refusée parce que dite dans un groupe vocal (nanoTime), force de 0 à 1. */
        public volatile long voix, groupe; public volatile float force;
        /** Ce que Vocal garde ouvert pour cette prise de parole ; sous le verrou de l'émission. */
        public AutoCloseable materiel; private volatile boolean fermee;
        public Emission(ServerPlayer j, UUID qui, ServerLevel l) { porteur = j; this.qui = qui; niveau = l; }
        public boolean fermee() { return fermee; }
        public static boolean depuis(long t, double secondes) { return t != 0 && System.nanoTime() - t < secondes * 1e9; }
        @Override public synchronized void close() { fermee = true; photo = null; EMISSIONS.remove(qui, this); if (materiel != null) try { materiel.close(); } catch (Exception e) { LOG.warn("Sono, fermeture : {}", e.toString()); } materiel = null; }
    }
    /** Le pavillon que ce point entend : le plus proche, s'il est à portée ; -1 sinon. Un seul par joueur, sinon la voix se double. */
    public static int entendu(List<Pavillon> l, Vec3 p, double portee) { int k = -1; double d = portee * portee; for (int i = 0; i < l.size(); i++) { double e = l.get(i).ou.distanceToSqr(p); if (e <= d) { d = e; k = i; } } return k; }
}
