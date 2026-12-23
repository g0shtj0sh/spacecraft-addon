package fr.scaddons.creatif.marque;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.grid.ShipBlockEntityHost;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.Violet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Un monde ouvert en SpaceCraft 0.3.0 SANS Creatif perd ses marques violettes, mais un bloc posé avec un objet créatif en garde
 * la preuve dans son entité de bloc. À chaque chargement (chunk ou vaisseau), un tel bloc sans marque redevient violet.
 */
public final class Soin {
    private Soin() {}

    private record Zone(ServerLevel level, int x, int z) {}

    private static final Set<Zone> ZONES = new HashSet<>();
    private static final Set<ShipEntity> VAISSEAUX = new HashSet<>();

    public static void chunk(ServerLevel level, LevelChunk chunk) {
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            if (aSoigner(be)) {
                ZONES.add(new Zone(level, chunk.getPos().x(), chunk.getPos().z()));
                return;
            }
        }
    }

    public static void vaisseau(ShipEntity ship) {
        VAISSEAUX.add(ship);
    }

    public static void vider() {
        ZONES.clear();
        VAISSEAUX.clear();
    }

    private static boolean aSoigner(BlockEntity be) {
        return Violet.cible(be.getBlockState()) && Creatif.pose(be);
    }

    /** Un tick après le chargement : les chunks voisins d'un gros bloc doivent être là, sinon on attend. */
    public static void tick() {
        if (!ZONES.isEmpty()) ZONES.removeIf(Soin::soigner);
        if (VAISSEAUX.isEmpty()) return;
        for (ShipEntity s : VAISSEAUX) if (!s.isRemoved()) soigner(s);
        VAISSEAUX.clear();
    }

    private static boolean soigner(Zone zone) {
        LevelChunk chunk = zone.level().getChunkSource().getChunkNow(zone.x(), zone.z());
        if (chunk == null) return true;
        boolean fini = true;
        for (BlockEntity be : List.copyOf(chunk.getBlockEntities().values())) {
            if (!aSoigner(be) || MarquesMonde.get(zone.level(), be.getBlockPos()) != 0) continue;
            boolean[] manque = {false};
            List<BlockPos> cases = cases(be.getBlockPos(), be.getBlockState(), p -> {
                LevelChunk c = zone.level().getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(p.getX()), SectionPos.blockToSectionCoord(p.getZ()));
                if (c == null) manque[0] = true;
                return c == null ? Blocks.AIR.defaultBlockState() : c.getBlockState(p);
            });
            if (manque[0]) fini = false;
            else for (BlockPos p : cases) MarquesMonde.setBrut(zone.level(), p, 1);
        }
        return fini;
    }

    private static void soigner(ShipEntity ship) {
        ShipBlockEntityHost host = ship.blockEntityHost();
        if (host == null) return;
        List<BlockPos> cases = new ArrayList<>();
        for (SEBlockEntity be : host.blockEntities()) {
            if (aSoigner(be) && MarquesVaisseau.get(ship, be.gridPos()) == 0) cases.addAll(cases(be.gridPos(), be.getBlockState(), ship::getBlockState));
        }
        if (!cases.isEmpty()) MarquesVaisseau.setBrut(ship, cases, 1);
    }

    private static List<BlockPos> cases(BlockPos pos, BlockState state, java.util.function.Function<BlockPos, BlockState> lire) {
        List<BlockPos> l = new ArrayList<>(MultiCellBlock.otherCells(pos, state, lire::apply));
        l.add(pos);
        return l;
    }
}
