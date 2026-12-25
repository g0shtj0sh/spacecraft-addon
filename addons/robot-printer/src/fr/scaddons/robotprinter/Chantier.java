package fr.scaddons.robotprinter;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.grid.GridMembership;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.interact.ShipInteractionRules;
import com.spacecraft.ship.math.AxisRotation;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/**
 * Un plan à sa place dans le monde, découpé en unités de travail (un bloc, ou un bloc multi-cases entier), dans l'ordre de construction.
 * Ne lit jamais le monde : tout vient du plan.
 */
public final class Chantier {
    /** fiche null : bloc de Minecraft, posé d'un coup contre « nombre » fois son objet. */
    public record Unite(BlockPos pos, BlockState etat, @Nullable ConstructionDefinition fiche, long[] cases) {
        public Item objet() {
            return etat.getBlock().asItem();
        }

        /** Une dalle double coûte deux dalles. */
        public int nombre() {
            return etat.hasProperty(SlabBlock.TYPE) && etat.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 2 : 1;
        }

        void coute(Lot l) {
            if (fiche == null) l.ajouter(objet(), nombre());
            else for (var g : fiche.groups()) l.ajouter(g.item(), g.count());
        }
    }

    public final BlueprintData plan;
    public final BlueprintTransform transform;
    public final BoundingBox boite;
    public final List<Unite> unites;
    /** Blocs de Minecraft montés à bord à l'instant de l'assemblage : SpaceCraft ne les assemble pas, ou ils tomberaient tant que leur support manque. */
    public final List<Unite> finitions;
    /** Toutes les cases du vaisseau -> rang de l'unité. */
    public final Long2IntOpenHashMap cases;

    private Chantier(BlueprintData plan, BlueprintTransform transform, BoundingBox boite, List<Unite> unites, List<Unite> finitions, Long2IntOpenHashMap cases) {
        this.plan = plan;
        this.transform = transform;
        this.boite = boite;
        this.unites = unites;
        this.finitions = finitions;
        this.cases = cases;
    }

    public static AxisRotation lacet(int quarts) {
        return BlueprintPrinter.yaw(Rotation.values()[Math.floorMod(quarts, 4)]);
    }

    /** Le nez du plan (sens du siège) part à l'opposé de la station ; sans siège, le plan garde son sens. */
    public static int quartsParDefaut(BlueprintData plan, Direction devant) {
        Direction nez = plan.anchorFacing();
        if (nez != null) for (int q = 0; q < 4; q++) if (lacet(q).apply(nez) == devant) return q;
        return 0;
    }

    public static Vec3i taille(BlueprintData plan, int quarts) {
        return BlueprintPrinter.rotatedSize(plan.bounds(), lacet(quarts));
    }

    public static BlueprintTransform transform(BlueprintData plan, int quarts, BlockPos min) {
        AxisRotation r = lacet(quarts);
        BoundingBox tourne = new BlueprintTransform(BlockPos.ZERO, r, BlockPos.ZERO).toGrid(plan.bounds());
        return new BlueprintTransform(min.offset(-tourne.minX(), -tourne.minY(), -tourne.minZ()), r, BlockPos.ZERO);
    }

    public static long coutTotalSecondes(Chantier c) {
        double s = 0;
        for (Unite u : c.unites) if (u.fiche != null) s += u.fiche.buildSeconds();
        return Math.round(s);
    }

    public Lot cout() {
        Lot l = new Lot();
        for (Unite u : unites) u.coute(l);
        for (Unite u : finitions) u.coute(l);
        return l;
    }

    /** Toutes les cases que le vaisseau occupera, finitions comprises. */
    public LongList toutesLesCases() {
        LongArrayList l = new LongArrayList(cases.size() + finitions.size());
        l.addAll(cases.keySet());
        for (Unite u : finitions) l.add(u.pos.asLong());
        return l;
    }

    /** Bloc de Minecraft que SpaceCraft accepte sur un vaisseau, et qui a son propre objet à donner (pas un chaudron plein, pas un pot garni). */
    private static boolean minecraft(BlockState s) {
        return s.getBlock().asItem() instanceof BlockItem b && b.getBlock() == s.getBlock()
            && (s.is(GridMembership.GRID_MEMBER) || !s.hasBlockEntity() && new ItemStack(b).is(ShipInteractionRules.SHIP_PLACEABLE));
    }

    private static boolean finition(BlockState s) {
        return !s.is(GridMembership.GRID_MEMBER) || s.getBlock() instanceof CarpetBlock || s.getBlock() instanceof LanternBlock;
    }

    /** Le chantier, ou la raison pour laquelle ce plan ne peut pas être imprimé. */
    public sealed interface Lecture permits Bon, Impossible {}
    public record Bon(Chantier chantier) implements Lecture {}
    public record Impossible(Component raison) implements Lecture {}

    private static Impossible non(String cle, Object... args) {
        return new Impossible(Component.translatable("gui.sc_robot_printer.refus." + cle, args));
    }

    public static Lecture lire(BlueprintData plan, int quarts, BlockPos min) {
        BlueprintTransform tr = transform(plan, quarts, min);
        BoundingBox boite = tr.toGrid(plan.bounds());
        Long2ObjectOpenHashMap<BlockState> etats = new Long2ObjectOpenHashMap<>(plan.blockCount());
        BlockState[] mauvais = new BlockState[1];
        List<Unite> finitions = new ArrayList<>();
        plan.forEachBlock((x, y, z, s) -> {
            BlockState t = plan.rotateState(s, tr.rotation());
            if (t == null) { mauvais[0] = s; return; }
            t = ShipAssembler.withoutFluid(t);
            boolean fiche = ConstructionDefinitions.get(t) != null;
            if (fiche ? ConstructionDefinitions.isHidden(t.getBlock()) || !t.is(GridMembership.GRID_MEMBER) : !minecraft(t)) { mauvais[0] = s; return; }
            if (!ShipAssembler.isEmbeddable(t, EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) { mauvais[0] = s; return; }
            if (!fiche && finition(t)) {
                BlockPos p = tr.toGrid(x, y, z);
                finitions.add(new Unite(p, t, null, new long[] {p.asLong()}));
                return;
            }
            etats.put(tr.toGrid(x, y, z).asLong(), t);
        });
        if (mauvais[0] != null) return non("bloc", mauvais[0].getBlock().getName());
        if (etats.isEmpty()) return non("vide");

        List<Unite> libres = new ArrayList<>();
        Long2IntOpenHashMap rang = new Long2IntOpenHashMap(etats.size());
        rang.defaultReturnValue(-1);
        for (var e : etats.long2ObjectEntrySet()) {
            BlockState s = e.getValue();
            if (MultiCellBlock.isSecondary(s)) continue;
            BlockPos p = BlockPos.of(e.getLongKey());
            ConstructionDefinition fiche = ConstructionDefinitions.get(s);
            if (fiche != null && s.hasProperty(SEBlock.FACING) && !fiche.allowedFacings().contains(s.getValue(SEBlock.FACING))) return non("sens", s.getBlock().getName());
            List<MultiCellBlock.Cell> autres = MultiCellBlock.secondaries(s, p);
            long[] cases = new long[1 + autres.size()];
            cases[0] = e.getLongKey();
            for (int i = 0; i < autres.size(); i++) {
                BlockState la = etats.get(autres.get(i).pos().asLong());
                if (la == null || la.getBlock() != s.getBlock() || !MultiCellBlock.isSecondary(la)) return non("incomplet", s.getBlock().getName());
                cases[i + 1] = autres.get(i).pos().asLong();
            }
            for (long c : cases) if (rang.put(c, libres.size()) != -1) return non("incomplet", s.getBlock().getName());
            libres.add(new Unite(p, s, fiche, cases));
        }
        if (rang.size() != etats.size()) return non("incomplet", plan.name());

        // du bas vers le haut, toujours accroché à ce qui est déjà construit
        double cx = (boite.minX() + boite.maxX()) / 2.0, cz = (boite.minZ() + boite.maxZ()) / 2.0;
        PriorityQueue<double[]> file = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : a[1] != b[1] ? Double.compare(a[1], b[1]) : Double.compare(a[2], b[2]));
        int depart = 0;
        double[] meilleure = null;
        for (int i = 0; i < libres.size(); i++) {
            double[] c = cle(libres.get(i), i, cx, cz);
            if (meilleure == null || c[0] < meilleure[0] || c[0] == meilleure[0] && c[1] < meilleure[1]) { meilleure = c; depart = i; }
        }
        boolean[] vu = new boolean[libres.size()];
        vu[depart] = true;
        file.add(meilleure);
        IntArrayList ordre = new IntArrayList(libres.size());
        while (!file.isEmpty()) {
            int i = (int) file.poll()[2];
            ordre.add(i);
            for (long c : libres.get(i).cases) for (Direction d : Direction.values()) {
                int v = rang.get(BlockPos.offset(c, d));
                if (v >= 0 && !vu[v]) { vu[v] = true; file.add(cle(libres.get(v), v, cx, cz)); }
            }
        }
        if (ordre.size() != libres.size()) return non("morceaux", libres.size() - ordre.size());
        List<Unite> unites = new ArrayList<>(libres.size());
        for (int i : ordre) unites.add(libres.get(i));
        for (int i = 0; i < unites.size(); i++) for (long c : unites.get(i).cases) rang.put(c, i);
        return new Bon(new Chantier(plan, tr, boite, List.copyOf(unites), List.copyOf(finitions), rang));
    }

    /**
     * Un plan posé dans le repère d'un vaisseau, pour le comparer et le réparer. Ce qui ne sait pas se refaire (bloc sans objet, case orpheline) est
     * ignoré, jamais bloquant ; aucun ordre.
     */
    static Chantier abord(BlueprintData plan, BlueprintTransform tr) {
        Long2ObjectOpenHashMap<BlockState> etats = new Long2ObjectOpenHashMap<>(plan.blockCount());
        plan.forEachBlock((x, y, z, s) -> {
            BlockState t = plan.rotateState(s, tr.rotation());
            if (t == null) return;
            t = ShipAssembler.withoutFluid(t);
            if (ConstructionDefinitions.get(t) != null ? !ConstructionDefinitions.isHidden(t.getBlock()) : minecraft(t)) etats.put(tr.toGrid(x, y, z).asLong(), t);
        });
        List<Unite> unites = new ArrayList<>(etats.size());
        suite:
        for (var e : etats.long2ObjectEntrySet()) {
            BlockState s = e.getValue();
            if (MultiCellBlock.isSecondary(s)) continue;
            BlockPos p = BlockPos.of(e.getLongKey());
            List<MultiCellBlock.Cell> autres = MultiCellBlock.secondaries(s, p);
            long[] cases = new long[1 + autres.size()];
            cases[0] = e.getLongKey();
            for (int i = 0; i < autres.size(); i++) {
                cases[i + 1] = autres.get(i).pos().asLong();
                BlockState la = etats.get(cases[i + 1]);
                if (la == null || la.getBlock() != s.getBlock()) continue suite;
            }
            unites.add(new Unite(p, s, ConstructionDefinitions.get(s), cases));
        }
        return new Chantier(plan, tr, tr.toGrid(plan.bounds()), unites, List.of(), rangs(unites));
    }

    /** Le même plan à la même place, réduit à ces unités, dans cet ordre. */
    Chantier avec(List<Unite> choix) {
        return new Chantier(plan, transform, boite, List.copyOf(choix), List.of(), rangs(choix));
    }

    private static Long2IntOpenHashMap rangs(List<Unite> unites) {
        Long2IntOpenHashMap rang = new Long2IntOpenHashMap();
        rang.defaultReturnValue(-1);
        for (int i = 0; i < unites.size(); i++) for (long c : unites.get(i).cases) rang.put(c, i);
        return rang;
    }

    private static double[] cle(Unite u, int i, double cx, double cz) {
        double dx = u.pos.getX() - cx, dz = u.pos.getZ() - cz;
        return new double[] {u.pos.getY(), dx * dx + dz * dz, i};
    }

    /** Une case voisine du vaisseau, hors du vaisseau, pour laquelle « test » est vrai ; null s'il n'y en a pas. */
    public @Nullable BlockPos voisin(java.util.function.Predicate<BlockPos> test) {
        for (long c : cases.keySet()) for (Direction d : Direction.values()) {
            long v = BlockPos.offset(c, d);
            if (cases.get(v) < 0 && test.test(BlockPos.of(v))) return BlockPos.of(v);
        }
        return null;
    }
}
