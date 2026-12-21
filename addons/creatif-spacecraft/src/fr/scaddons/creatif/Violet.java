package fr.scaddons.creatif;

import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.block.life.GasTankBlock;
import com.spacecraft.content.block.logistics.CargoContainerBlock;
import com.spacecraft.content.block.power.BatteryBlock;
import com.spacecraft.content.block.power.ReactorBlock;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.tools.ShipToolBlock;
import fr.scaddons.socle.Canal;
import fr.scaddons.socle.SocleMonde;
import fr.scaddons.socle.SocleVaisseau;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bloc créatif = bloc VIOLET (0.4.0) : c'est une MARQUE du socle (canal CREATIF) posée sur toutes ses cases,
 * rangée à part (chunk ou vaisseau). Aucune propriété n'est ajoutée aux blocs de SpaceCraft
 * (avant la 0.4.0 : propriété d'état sc_creatif, que les serveurs SpaceCraft refusent).
 */
public final class Violet {
    private Violet() {}

    /** Les blocs qui ont une version créative. */
    public static boolean cible(Block b) {
        return b instanceof BatteryBlock || b instanceof ReactorBlock || b instanceof GasTankBlock
            || b instanceof CargoContainerBlock || b instanceof ShipToolBlock;
    }

    public static boolean cible(BlockState s) {
        return s.getBlock() instanceof SEBlock && cible(s.getBlock());
    }

    /** Marque créative de l'entité de bloc (au sol ou sur un vaisseau). */
    public static boolean on(BlockEntity be) {
        Level level = be.getLevel();
        if (level == null) return false;
        if (be instanceof SEBlockEntity se) {
            GridContext ctx = se.gridContext();
            if (ctx != null && ctx.isShip()) {
                return ctx.ship().orElse(null) instanceof ShipEntity ship && SocleVaisseau.get(ship, be.getBlockPos(), Canal.CREATIF) != 0;
            }
        }
        return SocleMonde.get(level, be.getBlockPos(), Canal.CREATIF) != 0;
    }

    /** Toutes les cases du bloc posé en pos (au sol). */
    public static List<BlockPos> cases(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        List<BlockPos> toutes = new ArrayList<>(MultiCellBlock.otherCells(pos, s, level::getBlockState));
        toutes.add(pos);
        return toutes;
    }

    /** Marque (ou démarque) toutes les cases du bloc au sol ; renvoie le nombre de cases changées. */
    public static int marquer(ServerLevel level, BlockPos pos, boolean oui) {
        int n = 0;
        for (BlockPos p : cases(level, pos)) {
            if (cible(level.getBlockState(p)) && SocleMonde.set(level, p, Canal.CREATIF, oui ? 1 : 0)) n++;
        }
        return n;
    }
}
