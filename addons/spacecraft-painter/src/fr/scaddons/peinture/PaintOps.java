package fr.scaddons.peinture;

import com.spacecraft.content.block.ArmorBlock;
import com.spacecraft.content.block.WindowBlock;
import com.spacecraft.content.block.armor.ArmorShapeBlock;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import fr.scaddons.peinture.glass.GlassShapeBlock;
import fr.scaddons.peinture.glass.TintedGlassBlock;
import fr.scaddons.socle.Canal;
import fr.scaddons.socle.SocleMonde;
import fr.scaddons.socle.SocleVaisseau;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Peindre un bloc au sol ou dans un vaisseau SpaceCraft (0.4.0 : SANS toucher aux blocs de SpaceCraft).
 * - Armure de SpaceCraft : la couleur est une MARQUE du socle (canal PEINTURE), rangée à part du bloc.
 * - Vitres : la vitre de SpaceCraft peinte devient NOTRE bloc sc_painter:glass (et redevient window_block à la gomme) ;
 *   nos vitres en formes (sc_painter:glass_<forme>) portent leur couleur dans leur propre état.
 */
public final class PaintOps {
    private PaintOps() {
    }

    /** Armure de SpaceCraft (bloc plein léger/lourd + les formes), pas nos vitres en formes. */
    public static boolean armure(BlockState state) {
        Block b = state.getBlock();
        return (b instanceof ArmorBlock || b instanceof ArmorShapeBlock) && !(b instanceof GlassShapeBlock);
    }

    /** Vitre de SpaceCraft (window_block). */
    public static boolean vitreSpaceCraft(BlockState state) {
        return state.getBlock() instanceof WindowBlock && !(state.getBlock() instanceof TintedGlassBlock);
    }

    /** Une de nos vitres (couleur dans son état). */
    public static boolean vitreNous(BlockState state) {
        return state.hasProperty(PaintColor.PROPERTY);
    }

    public static boolean paintable(BlockState state) {
        return armure(state) || vitreSpaceCraft(state) || vitreNous(state);
    }

    public static PaintColor colorWorld(Level level, BlockPos pos, BlockState state) {
        if (vitreNous(state)) return state.getValue(PaintColor.PROPERTY);
        if (armure(state)) return PaintColor.byOrdinal(SocleMonde.get(level, pos, Canal.PEINTURE));
        return PaintColor.NONE;
    }

    public static PaintColor colorShip(ShipEntity ship, BlockPos local, BlockState state) {
        if (vitreNous(state)) return state.getValue(PaintColor.PROPERTY);
        if (armure(state)) return PaintColor.byOrdinal(SocleVaisseau.get(ship, local, Canal.PEINTURE));
        return PaintColor.NONE;
    }

    /** Nouvel état d'une VITRE peinte de cette couleur (le même état si rien à faire). */
    public static BlockState vitre(BlockState state, PaintColor color) {
        if (state.getBlock() instanceof TintedGlassBlock) {
            if (color == PaintColor.NONE) {
                return Painter.windowBlock().defaultBlockState().setValue(BuildStage.PROPERTY, state.getValue(BuildStage.PROPERTY));
            }
            return state.setValue(PaintColor.PROPERTY, color);
        }
        if (vitreNous(state)) return state.setValue(PaintColor.PROPERTY, color);
        if (vitreSpaceCraft(state) && color != PaintColor.NONE && BuildStage.isComplete(state)) {
            return Painter.GLASS.defaultBlockState().setValue(BuildStage.PROPERTY, state.getValue(BuildStage.PROPERTY))
                .setValue(PaintColor.PROPERTY, color);
        }
        return state;
    }

    /** Peint un bloc du monde. Renvoie vrai si quelque chose a changé. */
    public static boolean paintWorld(Level level, BlockPos pos, PaintColor color) {
        if (!(level instanceof ServerLevel sl)) return false;
        BlockState state = level.getBlockState(pos);
        if (armure(state)) return SocleMonde.set(sl, pos, Canal.PEINTURE, color.ordinal());
        BlockState next = vitre(state, color);
        if (next == state) return false;
        int flags = next.getBlock() == state.getBlock() ? Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_ALL;
        return level.setBlock(pos, next, flags);
    }

    /** Peint un bloc d'un vaisseau (coordonnées locales). */
    public static boolean paintShip(ShipEntity ship, BlockPos local, PaintColor color) {
        BlockState state = ship.getBlockState(local);
        if (armure(state)) return SocleVaisseau.set(ship, local, Canal.PEINTURE, color.ordinal());
        BlockState next = vitre(state, color);
        if (next == state) return false;
        ship.setBlockState(local, next);
        return true;
    }

    /** Peint tous les blocs peignables d'un vaisseau ; renvoie le nombre de blocs changés. */
    public static int paintWholeShip(ShipEntity ship, PaintColor color) {
        List<BlockPos> armures = new ArrayList<>();
        List<BlockPos> vitres = new ArrayList<>();
        ship.getStorage().forEachBlock((x, y, z, state) -> {
            if (armure(state)) armures.add(new BlockPos(x, y, z));
            else if (vitreNous(state) || vitreSpaceCraft(state)) vitres.add(new BlockPos(x, y, z));
        });
        int n = SocleVaisseau.setPlusieurs(ship, armures, Canal.PEINTURE, color.ordinal());
        for (BlockPos p : vitres) {
            if (paintShip(ship, p, color)) n++;
        }
        return n;
    }

    /** Vaisseau visé par le joueur (même logique que SpaceCraft). */
    public static Optional<ShipRaycast.Hit> shipHit(Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(range));
        return ShipManager.get(player.level()).raycast(eye, end);
    }
}
