package fr.scaddons.robotprinter;

import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.network.chat.Component;
import java.util.Set;
import java.util.HashSet;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.forcefield.ForceFieldBlock;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionAccess;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.ship.ShipEntity;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * L'ordre dans lequel défaire un vaisseau sans jamais le couper en deux : un arbre part d'un bloc de racine, et un bloc ne s'enlève que quand plus
 * rien n'est accroché à lui.
 */
final class Demontage {
    /** parent : rang de la pièce qui la tient, -1 pour la racine. */
    record Piece(BlockPos pos, long[] cases, int parent) {}

    final List<Piece> pieces = new ArrayList<>();
    private final int[] enfants;
    private final boolean[] faits;
    private int fin;
    int restants;
    /** Blocs que le vaisseau doit avoir d'après nous : un autre nombre, et quelqu'un d'autre y a touché. */
    int attendus;

    Demontage(ShipEntity ship) {
        Map<BlockPos, LongArrayList> groupes = new LinkedHashMap<>();
        ship.getStorage().forEachBlock((x, y, z, s) -> {
            if (ForceFieldBlock.is(s)) return;
            BlockPos p = new BlockPos(x, y, z);
            groupes.computeIfAbsent(MultiCellBlock.owner(p, s, ship::getBlockState), k -> new LongArrayList()).add(p.asLong());
        });
        List<BlockPos> tetes = new ArrayList<>(groupes.keySet());
        Long2IntOpenHashMap rang = new Long2IntOpenHashMap();
        rang.defaultReturnValue(-1);
        for (int i = 0; i < tetes.size(); i++) for (long c : groupes.get(tetes.get(i))) rang.put(c, i);
        boolean[] vu = new boolean[tetes.size()];
        List<Integer> departs = new ArrayList<>();
        for (int i = 0; i < tetes.size(); i++) departs.add(i);
        departs.sort(java.util.Comparator.comparingDouble(i -> note(ship, tetes.get(i))));     // un train d'atterrissage, sinon le plus bas : le vaisseau reste posé jusqu'au bout
        for (int depart : departs) {
            if (vu[depart]) continue;
            vu[depart] = true;
            int lu = pieces.size();
            ajouter(tetes.get(depart), groupes, -1);
            for (; lu < pieces.size(); lu++) for (long c : pieces.get(lu).cases) for (Direction d : Direction.values()) {
                int v = rang.get(BlockPos.offset(c, d));
                if (v < 0 || vu[v]) continue;
                vu[v] = true;
                ajouter(tetes.get(v), groupes, lu);
            }
        }
        enfants = new int[pieces.size()];
        for (Piece p : pieces) if (p.parent >= 0) enfants[p.parent]++;
        faits = new boolean[pieces.size()];
        restants = pieces.size();
        fin = pieces.size() - 1;
        attendus = ship.getStorage().builtCount();
    }

    private void ajouter(BlockPos p, Map<BlockPos, LongArrayList> groupes, int parent) {
        pieces.add(new Piece(p, groupes.get(p).toLongArray(), parent));
    }

    /** L'ancien train et son successeur de la 0.4.0. */
    private static boolean train(BlockState s) {
        return s.is(ModBlocks.LANDING_GEAR) || s.is(ModBlocks.LANDING_GEAR_1X3X2);
    }

    private static double note(ShipEntity ship, BlockPos p) {
        return ship.getTransform().toWorld(Vec3.atCenterOf(p)).y - (train(ship.getBlockState(p)) ? 10000 : 0);
    }

    /** La pièce la plus loin de la racine que personne ne démonte et à laquelle plus rien n'est accroché ; -1 s'il n'y en a pas. */
    int suivante(int[] prises) {
        while (fin >= 0 && faits[fin]) fin--;
        suite:
        for (int i = fin; i >= 0; i--) {
            if (faits[i] || enfants[i] > 0) continue;
            for (int p : prises) if (p == i) continue suite;
            return i;
        }
        return -1;
    }

    void retirer(int i) {
        if (faits[i]) return;
        faits[i] = true;
        restants--;
        if (pieces.get(i).parent >= 0) enfants[pieces.get(i).parent]--;
    }

    // ================= comptes =================
    /** Une pile qu'un simple nombre décrit en entier : ni usure, ni nom, ni contenu. */
    static boolean simple(ItemStack s) {
        return s.getComponentsPatch().isEmpty();
    }

    /** Tout ce que démonter ce vaisseau rendrait : composants montés, blocs de Minecraft, contenu des conteneurs. */
    static Lot aBord(ShipEntity ship, GridContext bord) {
        Lot l = new Lot();
        Map<BlockState, List<ItemStack>> blocs = new HashMap<>();
        for (long k : ship.getStorage().blockCount() == 0 ? new long[0] : cases(ship)) {
            BlockPos p = BlockPos.of(k);
            BlockState s = ship.getBlockState(p);
            if (!MultiCellBlock.owner(p, s, ship::getBlockState).equals(p) || MultiCellBlock.isDebris(p, s, ship::getBlockState)) continue;
            ConstructionDefinition fiche = ConstructionDefinitions.get(s);
            if (fiche == null) {
                for (ItemStack b : s.hasBlockEntity() ? butin(ship, p, s) : blocs.computeIfAbsent(s, x -> butin(ship, p, x))) if (simple(b)) l.ajouter(b.getItem(), b.getCount());
            } else for (int i = 0, n = ConstructionAccess.read(fiche, s, ship.getConstructionState(p)).mounted(); i < n; i++) l.ajouter(fiche.unit(i), 1);
            if (s.hasBlockEntity()) for (ItemStack c : ConstructionService.peekContents(bord, p)) if (simple(c)) l.ajouter(c.getItem(), c.getCount());
        }
        return l;
    }

    /** Sans le voile des champs de force : son cadre le pose et le reprend seul, il ne coûte et ne rend rien. */
    private static long[] cases(ShipEntity ship) {
        LongArrayList l = new LongArrayList();
        ship.getStorage().forEachBlock((x, y, z, s) -> { if (!ForceFieldBlock.is(s)) l.add(BlockPos.asLong(x, y, z)); });
        return l.toLongArray();
    }

    /** Un bloc de Minecraft rend ce qu'il rendrait à un outil Toucher de soie : le bloc lui-même. */
    static List<ItemStack> butin(ShipEntity ship, BlockPos p, BlockState s) {
        if (!(ship.level() instanceof ServerLevel monde)) return List.of();
        ItemStack outil = new ItemStack(Items.NETHERITE_PICKAXE);
        outil.enchant(monde.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        GridContext bord = ship.gridContext();
        return Block.getDrops(s, monde, BlockPos.containing(ship.getTransform().toWorld(Vec3.atCenterOf(p))), bord == null || !s.hasBlockEntity() ? null : bord.getBlockEntity(p), null, outil);
    }

    /** Un objet rangé à bord qu'on ne saurait pas rendre à l'identique (outil usé, objet renommé, boîte pleine) ; null s'il n'y en a pas. */
    static @Nullable Component aViderAvant(ShipEntity ship, GridContext bord) {
        Set<BlockState> vus = new HashSet<>();
        for (long k : cases(ship)) {
            BlockPos p = BlockPos.of(k);
            BlockState b = ship.getBlockState(p);
            if (b.hasBlockEntity()) for (ItemStack s : ConstructionService.peekContents(bord, p)) if (!simple(s)) return s.getHoverName();
            // bloc de Minecraft qui ne se rend pas entier : rien à ramasser (gâteau, générateur), ou des données à lui (bannière à motifs, coffre nommé)
            if (ConstructionDefinitions.get(b) != null || !b.hasBlockEntity() && !vus.add(b)) continue;
            List<ItemStack> butin = butin(ship, p, b);
            boolean moitie = b.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || b.hasProperty(BlockStateProperties.BED_PART);
            if (butin.isEmpty() && !moitie || !butin.stream().allMatch(Demontage::simple)) return b.getBlock().getName();
        }
        return null;
    }

    /** Vide ce conteneur de SpaceCraft dans « vers », avant de le meuler : un réacteur encore chargé exploserait. */
    static void vider(GridContext bord, BlockPos p, Lot vers) {
        if (!(bord.getBlockEntity(p) instanceof SEBlockEntity b && b instanceof Container c)) return;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.isEmpty() || !simple(s)) continue;
            s = c.removeItemNoUpdate(i);
            vers.ajouter(s.getItem(), s.getCount());
            c.setChanged();
        }
    }

    static void toutVider(ShipEntity ship, GridContext bord, Lot vers) {
        for (long k : cases(ship)) if (ship.getBlockState(BlockPos.of(k)).hasBlockEntity()) vider(bord, BlockPos.of(k), vers);
    }
}
