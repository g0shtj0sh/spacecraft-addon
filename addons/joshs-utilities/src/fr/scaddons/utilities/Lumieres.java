package fr.scaddons.utilities;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ce qui brille éclaire (règle de Josh, 25/12). Marche, arrêt et rupture ne sont pas dans l'état du bloc : le moteur de lumière de Minecraft et celui des
 * vaisseaux demandent donc ici le niveau d'une case, d'après l'aspect dit par le serveur. En chantier, abîmé, éteint ou inconnu : 0.
 */
public final class Lumieres {
    private Lumieres() { }
    /** Nos blocs qui peuvent briller. */
    public interface Lumineux { }
    /** Un monde garde l'aspect de nos machines (case principale) et rails posés ; lu aussi par le fil de lumière du serveur. */
    public interface Monde { Map<Long, Byte> ju$aspects(); }
    private static final Map<Block, int[]> NIVEAUX = new IdentityHashMap<>();
    private static void n(Block b, int... parAspect) { NIVEAUX.put(b, parAspect); }
    // Un nombre par aspect, dans l'ordre des modèles ; outils/ressources.py refuse un modèle lumineux à 0, ou l'inverse.
    static {
        n(Utilities.CHAMP_RAIL, 10, 0);
        n(Utilities.CHAMP, 4, 0);
        n(Utilities.BOUCLIER, 10, 13, 7, 0);
        n(Utilities.CAMOUFLAGE, 6, 0);
        n(Utilities.STOCKAGE, 4, 0);
        n(Utilities.ASPIRATEUR, 3, 0);
        n(Utilities.BOUCHE, 2, 0);
        n(Utilities.SONO, 3, 4, 0);
        n(Utilities.HAUT_PARLEUR, 0, 4);
        n(Utilities.JUKEBOX, 7, 4, 0);
        n(Utilities.ENCEINTE, 3, 0);
    }

    /** Lumière d'une case de cette machine sous cet aspect. */
    public static int niveau(BlockState s, int aspect) {
        int[] n = NIVEAUX.get(s.getBlock()); return n == null || aspect < 0 || aspect >= n.length || s.getValue(BuildStage.PROPERTY) != BuildStage.COMPLETE ? 0 : n[aspect];
    }
    public static BlockPos principale(BlockState s, BlockPos p) { return s.getBlock() instanceof FootprintBlock b ? b.mainCell(s, p) : p; }
    /** Moteur de lumière de Minecraft, monde du serveur ou du joueur. */
    public static int duMonde(BlockGetter m, BlockState s, long p) { return m instanceof Monde l ? niveau(s, l.ju$aspects().getOrDefault(principale(s, BlockPos.of(p)).asLong(), (byte) -1)) : 0; }

    /** Une machine du monde change d'aspect, ou le dit pour la première fois : ses cases sont recalculées. */
    public static void machine(Level l, BlockPos p, int aspect) {
        Byte avant = ((Monde) l).ju$aspects().put(p.asLong(), (byte) aspect); if (avant != null && avant == aspect) return; cases(l, p); }
    private static void cases(Level l, BlockPos p) {
        var m = l.getLightEngine(); m.checkBlock(p);
        if (l.isLoaded(p)) { BlockState s = l.getBlockState(p); if (s.getBlock() instanceof MultiCellBlock) for (var q : MultiCellBlock.secondaries(s, p)) m.checkBlock(q.pos()); }
    }
    /** Joueur : la lumière reçue avec un morceau de terrain peut dater d'avant l'aspect. tout : chaque machine de ce morceau ; sinon seulement une machine plus sombre que ce qu'elle donne. */
    public static void revoir(Level l, java.util.function.LongPredicate ou, boolean tout) {
        for (var e : ((Monde) l).ju$aspects().entrySet()) if (ou.test(e.getKey())) {
            BlockPos p = BlockPos.of(e.getKey()); if (!l.isLoaded(p)) continue; BlockState s = l.getBlockState(p); if (!(s.getBlock() instanceof Lumineux)) continue;
            if (tout || l.getBrightness(LightLayer.BLOCK, p) < niveau(s, e.getValue())) cases(l, p);
        }
    }
    /** Les rails du tour d'un cadre posé dans le monde. */
    public static void rails(Level l, BlockPos a, BlockPos b, net.minecraft.core.Direction.Axis plan, boolean allume) {
        Map<Long, Byte> t = ((Monde) l).ju$aspects(); byte v = (byte) (allume ? 0 : 1);
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            boolean bord = false; for (var x : net.minecraft.core.Direction.Axis.values()) bord |= x != plan && (p.get(x) == a.get(x) || p.get(x) == b.get(x));
            if (bord) { Byte avant = t.put(p.asLong(), v); if (avant == null || avant != v) l.getLightEngine().checkBlock(p.immutable()); }
        }
    }
}
