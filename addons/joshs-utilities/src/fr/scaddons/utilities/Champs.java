package fr.scaddons.utilities;
import com.mojang.serialization.Codec;
import com.spacecraft.pressure.*;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.utilities.mixin.*;
import it.unimi.dsi.fastutil.longs.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.*;

/** Champs allumés d'un monde ou d'un vaisseau : case -> masque des faces fermées. Aucun bloc posé. */
public final class Champs extends SavedData {
    static final Codec<Champs> CODEC = Codec.LONG.listOf().xmap(Champs::lire, Champs::ecrire);
    static final SavedDataType<Champs> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath("joshs_utilities", "champs"), Champs::new, CODEC, null);
    private static final Map<ShipBlockStorage, Champs> VAISSEAUX = Collections.synchronizedMap(new WeakHashMap<>());
    final Long2ByteOpenHashMap faces = new Long2ByteOpenHashMap();
    /** colonne -> hauteurs fermées vers le haut (un champ posé au plafond ne compte pas dans la carte des hauteurs du jeu) */
    private final Long2IntOpenHashMap plafonds = new Long2IntOpenHashMap();

    public static Champs duMonde(ServerLevel l) { Champs c = l.getDataStorage().get(TYPE); return c == null || c.faces.isEmpty() ? null : c; }
    public static Champs duVaisseau(ShipBlockStorage s) { return VAISSEAUX.get(s); }
    static Champs pour(ServerLevel l) { return l.getDataStorage().computeIfAbsent(TYPE); }
    static Champs pour(ShipBlockStorage s) { return VAISSEAUX.computeIfAbsent(s, x -> new Champs()); }

    static Champs lire(List<Long> l) { Champs c = new Champs(); for (int i = 0; i + 1 < l.size(); i += 2) c.faces.put((long) l.get(i), (byte) (long) l.get(i + 1)); c.refaire(); return c; }
    List<Long> ecrire() { List<Long> l = new ArrayList<>(); for (var e : faces.long2ByteEntrySet()) { l.add(e.getLongKey()); l.add((long) e.getByteValue()); } return l; }

    void poser(BlockPos a, BlockPos b, Direction face, boolean allume) {
        byte bit = (byte) (1 << face.get3DDataValue());
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            long k = p.asLong(); byte m = faces.get(k); m = (byte) (allume ? m | bit : m & ~bit);
            if (m == 0) faces.remove(k); else faces.put(k, m);
        }
        refaire(); setDirty();
    }
    void regler(BlockPos a, BlockPos b, Direction face, boolean allume, RoomManager pieces, long t) {
        poser(a, b, face, allume);
        // deux états d'étanchéité différents : SpaceCraft marque lui-même les pièces touchées à recalculer
        for (BlockPos p : BlockPos.betweenClosed(a, b)) pieces.onBlockChanged(p.immutable(), Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), t);
    }
    /** Toutes les cases du cadre sont-elles fermées de ce côté ? */
    boolean tendu(BlockPos a, BlockPos b, Direction face) { int bit = 1 << face.get3DDataValue(); for (BlockPos p : BlockPos.betweenClosed(a, b)) if ((faces.get(p.asLong()) & bit) == 0) return false; return true; }
    private void refaire() { plafonds.clear(); for (long k : faces.keySet()) { BlockPos p = BlockPos.of(k); int m = faces.get(k), y = (m & 2) != 0 ? p.getY() : (m & 1) != 0 ? p.getY() - 1 : Integer.MIN_VALUE;
        if (y != Integer.MIN_VALUE) { long c = BlockPos.asLong(p.getX(), 0, p.getZ()); plafonds.put(c, Math.max(y, plafonds.getOrDefault(c, Integer.MIN_VALUE))); } } }

    public AirtightProfile profil(long pos, AirtightProfile p) {
        int m = faces.get(pos);
        return m == 0 || (p.sealedMask() | m) == p.sealedMask() ? p : Etancheite.ju$intern(p.sealedMask() | m, ((Profil) (Object) p).ju$faces());
    }
    public boolean sousPlafond(long pos) { return BlockPos.getY(pos) <= plafonds.getOrDefault(BlockPos.asLong(BlockPos.getX(pos), 0, BlockPos.getZ(pos)), Integer.MIN_VALUE); }
}
