package fr.scaddons.socle;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.storage.ShipBlockStorage;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * Marques des blocs d'un VAISSEAU : rangées à côté de ses blocs (ShipBlockStorage, coordonnées locales),
 * sauvegardées avec l'entité du vaisseau (clé « sc_addons_core »), envoyées aux joueurs qui le voient (VaisseauPayload).
 * Elles suivent l'assemblage, le désassemblage, la fusion et la séparation (mixins de lecture dans fr.scaddons.socle.mixin).
 */
public final class SocleVaisseau {
    private SocleVaisseau() {}

    private static final Set<ShipEntity> A_ENVOYER = Collections.newSetFromMap(new WeakHashMap<>());

    public static Marques de(ShipBlockStorage storage) {
        Marques m = ((StockageMarques) (Object) storage).sca$marques();
        return m == null ? Marques.VIDE : m;
    }

    public static void poser(ShipBlockStorage storage, Marques m) {
        ((StockageMarques) (Object) storage).sca$setMarques(m == null || m.isEmpty() ? null : m);
    }

    public static int get(ShipEntity ship, BlockPos local) {
        return de(ship.getStorage()).get(local.asLong());
    }

    public static int get(ShipEntity ship, BlockPos local, Canal canal) {
        return canal.lire(get(ship, local));
    }

    /** Serveur : change le canal d'un bloc du vaisseau ; vrai si changé (envoi aux joueurs en fin de tick). */
    public static boolean set(ShipEntity ship, BlockPos local, Canal canal, int valeur) {
        ShipBlockStorage s = ship.getStorage();
        Marques cur = de(s);
        int old = cur.get(local.asLong());
        int neu = canal.ecrire(old, valeur);
        if (old == neu) return false;
        Marques next = cur.copie();
        next.set(local.asLong(), neu);
        poser(s, next);
        aEnvoyer(ship);
        return true;
    }

    /** Serveur : plusieurs blocs d'un coup (une seule copie). */
    public static int setPlusieurs(ShipEntity ship, Iterable<BlockPos> locaux, Canal canal, int valeur) {
        ShipBlockStorage s = ship.getStorage();
        Marques next = de(s).copie();
        int n = 0;
        for (BlockPos p : locaux) {
            int old = next.get(p.asLong());
            if (next.set(p.asLong(), canal.ecrire(old, valeur))) n++;
        }
        if (n > 0) {
            poser(s, next);
            aEnvoyer(ship);
        }
        return n;
    }

    /** Serveur : transforme la valeur entière des marques de plusieurs blocs (une seule copie, un seul envoi). */
    public static int changer(ShipEntity ship, Iterable<BlockPos> locaux, java.util.function.IntUnaryOperator f) {
        ShipBlockStorage s = ship.getStorage();
        Marques next = de(s).copie();
        int n = 0;
        for (BlockPos p : locaux) if (next.set(p.asLong(), f.applyAsInt(next.get(p.asLong())))) n++;
        if (n > 0) {
            poser(s, next);
            aEnvoyer(ship);
        }
        return n;
    }

    /** Serveur : valeur entière des marques sur plusieurs blocs (ex. un bloc posé d'après un plan). */
    public static int setBrut(ShipEntity ship, Iterable<BlockPos> locaux, int valeur) {
        ShipBlockStorage s = ship.getStorage();
        Marques next = de(s).copie();
        int n = 0;
        for (BlockPos p : locaux) if (next.set(p.asLong(), valeur)) n++;
        if (n > 0) {
            poser(s, next);
            aEnvoyer(ship);
        }
        return n;
    }

    public static void aEnvoyer(ShipEntity ship) {
        if (!ship.level().isClientSide()) {
            synchronized (A_ENVOYER) {
                A_ENVOYER.add(ship);
            }
        }
    }

    /** Fin de tick serveur : envoie les vaisseaux changés. */
    static void envoyerChangements() {
        ShipEntity[] list;
        synchronized (A_ENVOYER) {
            if (A_ENVOYER.isEmpty()) return;
            list = A_ENVOYER.toArray(new ShipEntity[0]);
            A_ENVOYER.clear();
        }
        for (ShipEntity ship : list) {
            if (ship.isRemoved()) continue;
            VaisseauPayload p = new VaisseauPayload(ship.getId(), de(ship.getStorage()));
            for (ServerPlayer pl : PlayerLookup.tracking(ship)) {
                if (ServerPlayNetworking.canSend(pl, VaisseauPayload.TYPE)) ServerPlayNetworking.send(pl, p);
            }
        }
    }

    static void envoyerA(ServerPlayer player, ShipEntity ship) {
        Marques m = de(ship.getStorage());
        if (!m.isEmpty() && ServerPlayNetworking.canSend(player, VaisseauPayload.TYPE)) {
            ServerPlayNetworking.send(player, new VaisseauPayload(ship.getId(), m));
        }
    }

    /** Pour /socle : nombre de vaisseaux en attente d'envoi. */
    static int enAttente() {
        synchronized (A_ENVOYER) {
            return A_ENVOYER.size();
        }
    }

    static Map<String, Integer> stats() {
        return Map.of("attente", enAttente());
    }
}
