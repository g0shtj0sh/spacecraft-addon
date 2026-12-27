package fr.scaddons.utilities.client;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.*;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.utilities.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.*;
import net.minecraft.world.level.block.state.BlockState;

/**
 * L'aspect des machines et des rails, dit par le serveur : SpaceCraft ne garde aucune entité de bloc chez le joueur à bord d'un vaisseau.
 * Lu par les fils qui maillent ; un changement ne refait que les sections touchées, rien n'est calculé à chaque image.
 */
public final class Modules {
    private Modules() { }
    public static final int MONDE = -1;
    /** Un cadre connu, rails compris : il dit l'intérieur de chaque rail et s'il est allumé. */
    record Cadre(BlockPos a, BlockPos b, Direction.Axis plan, boolean allume) {
        /** Le rail est-il sur le tour ? Rend ses une ou deux directions vers l'ouverture, sinon null. */
        Direction[] interieur(BlockPos p) {
            Direction un = null, deux = null;
            for (Direction.Axis x : Direction.Axis.values()) {
                int v = p.get(x), min = a.get(x), max = b.get(x); if (v < min || v > max) return null; if (x == plan || v != min && v != max) continue;
                Direction d = Direction.fromAxisAndDirection(x, v == min ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE); if (un == null) un = d; else deux = d;
            }
            return un == null ? null : deux == null ? new Direction[] {un} : new Direction[] {un, deux};
        }
    }
    /** Ce qu'on sait d'un lieu : un vaisseau, ou le monde. */
    public static final class Lieu {
        final Map<BlockPos, Byte> aspects = new ConcurrentHashMap<>(); final Map<BlockPos, Cadre> cadres = new ConcurrentHashMap<>();
        /** Aspect de la machine dont la case principale est p, ou -1 : le serveur n'a encore rien dit. */
        int aspect(BlockPos p) { return aspects.getOrDefault(p, (byte) -1); }
        Cadre cadre(BlockPos p) { for (Cadre c : cadres.values()) if (c.interieur(p) != null) return c; return null; }
    }
    /** Copie de section et vue de maillage d'un vaisseau : elles portent le lieu jusqu'au fil qui maille. */
    public interface Porteur { Lieu ju$lieu(); default void ju$lieu(Lieu l) { } default BlockPos ju$local(BlockPos p) { return p; } }
    private static final Map<Integer, Lieu> LIEUX = new ConcurrentHashMap<>(); static final Lieu VIDE = new Lieu();
    static Lieu monde() { return LIEUX.getOrDefault(MONDE, VIDE); }
    /** Le lieu d'un vaisseau, trouvé par ses blocs (fil de rendu). */
    public static Lieu de(ShipBlockStorage blocs) { for (var e : LIEUX.entrySet()) if (e.getKey() != MONDE) { ShipEntity v = Effets.vaisseau(e.getKey()); if (v != null && v.getStorage() == blocs) return e.getValue(); } return VIDE; }
    /** Le lieu dont ce fil calcule la lumière. */
    private static final ThreadLocal<Lieu> COURANT = new ThreadLocal<>();
    public static Lieu lieu() { return COURANT.get(); }
    public static void dans(Lieu l, Runnable r) { Lieu avant = COURANT.get(); COURANT.set(l); try { r.run(); } finally { COURANT.set(avant); } }
    /** Lumière d'une case de vaisseau à nous. */
    public static int lumiere(BlockState s, int x, int y, int z) {
        Lieu l = COURANT.get(); if (l == null) return 0; BlockPos p = new BlockPos(x, y, z);
        if (s.is(Utilities.CHAMP_RAIL)) { Cadre c = l.cadre(p); return Lumieres.niveau(s, c != null && c.allume ? 0 : 1); } return Lumieres.niveau(s, l.aspect(Lumieres.principale(s, p)));
    }
    /** Morceaux de terrain arrivés, et quand y revoir la lumière de nos machines (la leur est posée après leur chargement). */
    static final Map<Long, Long> ARRIVES = new HashMap<>();
    static void revoirLumiere(ClientLevel l) {
        long t = l.getGameTime(); if (t % 20 == 0) Lumieres.revoir(l, p -> true, false); if (ARRIVES.isEmpty()) return; Set<Long> prets = new HashSet<>();
        ARRIVES.entrySet().removeIf(e -> { boolean oui = t >= e.getValue(); if (oui) prets.add(e.getKey()); return oui; });
        if (!prets.isEmpty()) Lumieres.revoir(l, p -> prets.contains(net.minecraft.world.level.ChunkPos.pack(BlockPos.getX(p) >> 4, BlockPos.getZ(p) >> 4)), true);
    }
    static void oublier() { ARRIVES.clear(); LIEUX.clear(); }

    static void recevoir(Envois.Visuel p) {
        Byte avant = LIEUX.computeIfAbsent(p.vaisseau(), k -> new Lieu()).aspects.put(p.ou(), p.aspect()); if (avant == null || avant != p.aspect()) refaire(p.vaisseau(), p.ou(), p.ou());
        if (p.vaisseau() == MONDE && Effets.monde != null) Lumieres.machine(Effets.monde, p.ou(), p.aspect());
    }
    static void recevoir(Envois.Champ p) {
        Lieu l = LIEUX.computeIfAbsent(p.vaisseau(), k -> new Lieu()); Cadre c = new Cadre(p.a(), p.b(), p.face().getAxis(), p.etat() == Envois.CHAMP_TENDU), avant = l.cadres.put(p.commande(), c); if (c.equals(avant)) return;
        if (p.vaisseau() == MONDE && Effets.monde != null) { if (avant != null) Lumieres.rails(Effets.monde, avant.a, avant.b, avant.plan, false); Lumieres.rails(Effets.monde, c.a, c.b, c.plan, c.allume); }
        if (avant != null && !(avant.a.equals(c.a) && avant.b.equals(c.b))) refaire(p.vaisseau(), avant.a, avant.b); refaire(p.vaisseau(), c.a, c.b);
    }
    private static void refaire(int lieu, BlockPos a, BlockPos b) {
        ClientLevel m = Effets.monde; if (m == null) return;
        if (lieu == MONDE) { m.setSectionRangeDirty(a.getX() - 1 >> 4, a.getY() - 1 >> 4, a.getZ() - 1 >> 4, b.getX() + 1 >> 4, b.getY() + 1 >> 4, b.getZ() + 1 >> 4); return; }
        ShipEntity v = Effets.vaisseau(lieu); if (v == null || !(v.getClientExtension() instanceof ClientShipState s)) return;
        // un point par section suffit : la marque prend déjà les voisines
        for (int x = a.getX(); ; x = Math.min(x + 16, b.getX())) { for (int y = a.getY(); ; y = Math.min(y + 16, b.getY())) { for (int z = a.getZ(); ; z = Math.min(z + 16, b.getZ())) { s.mesh().markBlockDirty(x, y, z); if (z == b.getZ()) break; } if (y == b.getY()) break; } if (x == b.getX()) break; }
    }
}
