package fr.scaddons.robotprinter;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.AxisRotation;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Reconnaît un vaisseau à sa forme, quand son identifiant ne dit plus rien (désassemblé puis réassemblé, petit morceau). */
final class Forme {
    private static final int PAIRES_MAX = 6000, TYPES = 3, FINALISTES = 24;

    /** bons : blocs du vaisseau conformes au plan ainsi posé ; note : les bons moins les contraires. */
    record Pose(BlueprintData plan, BlueprintTransform transform, int bons, int note) {}

    /** ambigu : une autre réponse vaut autant et ne donnerait pas le même vaisseau. */
    record Trouve(int rang, Pose pose, boolean ambigu) {}

    private record Bloc(BlockPos pos, BlockState etat) {}
    private record Essai(int rotation, BlockPos origine) {}

    private Forme() {}

    /** Le meilleur de ces plans pour ce vaisseau ; null si aucun n'explique au moins « part » de ses blocs. */
    static @Nullable Trouve chercher(ShipEntity ship, List<BlueprintData> plans, double part) {
        Map<Block, List<Bloc>> bord = new HashMap<>();
        ship.getStorage().forEachBlock((x, y, z, s) -> { if (!MultiCellBlock.isSecondary(s)) bord.computeIfAbsent(s.getBlock(), b -> new ArrayList<>()).add(new Bloc(new BlockPos(x, y, z), s)); });
        int total = bord.values().stream().mapToInt(List::size).sum(), mini = Math.max(Math.min(4, total), (int) Math.ceil(part * total));
        int rang = -1;
        List<Pose> egales = new ArrayList<>();
        for (int i = 0; i < plans.size(); i++) for (Pose p : poses(ship, bord, plans.get(i), mini)) {
            int avant = egales.isEmpty() ? Integer.MIN_VALUE : egales.getFirst().note;
            if (p.bons < mini || p.note < avant) continue;
            if (p.note > avant) { egales.clear(); rang = i; }
            egales.add(p);
        }
        if (egales.isEmpty()) return null;
        Pose p = egales.getFirst();
        return new Trouve(rang, p, egales.stream().skip(1).anyMatch(q -> !memes(p, q)));
    }

    /** Les meilleures poses de ce plan, à égalité. */
    private static List<Pose> poses(ShipEntity ship, Map<Block, List<Bloc>> bord, BlueprintData plan, int mini) {
        Map<Block, List<Bloc>> prevus = new HashMap<>();
        plan.forEachBlock((x, y, z, s) -> { if (!MultiCellBlock.isSecondary(s)) prevus.computeIfAbsent(s.getBlock(), b -> new ArrayList<>()).add(new Bloc(new BlockPos(x, y, z), s)); });
        int communs = 0;
        for (var e : bord.entrySet()) communs += Math.min(e.getValue().size(), prevus.getOrDefault(e.getKey(), List.of()).size());
        if (communs < mini) return List.of();
        // les blocs les plus rares désignent la pose presque à eux seuls ; plusieurs sortes, au cas où l'une manque ou a bougé
        List<Block> rares = bord.keySet().stream().filter(prevus::containsKey).sorted(Comparator.comparingLong(b -> (long) bord.get(b).size() * prevus.get(b).size())).limit(TYPES).toList();
        Object2IntOpenHashMap<Essai> voix = new Object2IntOpenHashMap<>();
        for (Block b : rares) {
            List<Bloc> la = bord.get(b), voulu = prevus.get(b);
            int pas = (int) Math.max(1, (long) la.size() * voulu.size() / PAIRES_MAX);
            for (int r = 0; r < AxisRotation.ALL.size(); r++) {
                AxisRotation rot = AxisRotation.byIndex(r);
                for (Bloc v : voulu) {
                    BlockState t = plan.rotateState(v.etat, rot);
                    if (t == null) continue;
                    BlockPos q = rot.apply(v.pos.getX(), v.pos.getY(), v.pos.getZ());
                    for (int i = 0; i < la.size(); i += pas) if (BlueprintData.matches(t, la.get(i).etat)) voix.addTo(new Essai(r, la.get(i).pos.subtract(q)), 1);
                }
            }
        }
        List<Pose> l = new ArrayList<>();
        Map<Integer, Map<BlockState, BlockState>> tournes = new HashMap<>();
        for (var e : voix.object2IntEntrySet().stream().sorted((a, b) -> b.getIntValue() - a.getIntValue()).limit(FINALISTES).toList()) {
            Essai essai = e.getKey();
            AxisRotation rot = AxisRotation.byIndex(essai.rotation);
            Map<BlockState, BlockState> tourne = tournes.computeIfAbsent(essai.rotation, k -> new HashMap<>());
            BlueprintTransform tr = new BlueprintTransform(essai.origine, rot, BlockPos.ZERO);
            int[] n = new int[2];
            for (List<Bloc> v : prevus.values()) for (Bloc b : v) {
                BlockState la = ship.getBlockState(tr.toGrid(b.pos));
                if (la.isAir()) continue;
                BlockState t = tourne.computeIfAbsent(b.etat, s -> { BlockState x = plan.rotateState(s, rot); return x == null ? s : x; });
                n[BlueprintData.matches(t, la) ? 0 : 1]++;
            }
            l.add(new Pose(plan, tr, n[0], n[0] - n[1]));
        }
        int mieux = l.stream().mapToInt(Pose::note).max().orElse(0);
        l.removeIf(p -> p.note < mieux);
        return l;
    }

    /** Les deux poses demandent-elles exactement le même vaisseau (plan symétrique, même plan mémorisé deux fois) ? */
    private static boolean memes(Pose a, Pose b) {
        if (a.plan.blockCount() != b.plan.blockCount()) return false;
        boolean[] oui = {true};
        a.plan.forEachBlock((x, y, z, s) -> {
            if (!oui[0]) return;
            BlockState ici = a.plan.rotateState(s, a.transform.rotation()), la = b.plan.rotateState(b.plan.getBlockState(b.transform.toPlan(a.transform.toGrid(x, y, z))), b.transform.rotation());
            oui[0] = ici != null && la != null && BlueprintData.matches(ici, la);
        });
        return oui[0];
    }
}
