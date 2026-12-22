package fr.scaddons.socle.verre;

import com.spacecraft.content.block.WindowBlock;
import com.spacecraft.content.block.armor.ArmorShapeBlock;
import com.spacecraft.content.block.armor.shape.ShapeProfiles;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Ce que toutes les vitres ont en commun : celle de SpaceCraft, la vitre peinte de Painter et les vitres en formes. */
public final class Verre {
    private Verre() {}

    public static boolean est(BlockState s) {
        return s.getBlock() instanceof GlassShapeBlock || s.getBlock() instanceof WindowBlock;
    }

    /** Couleur dans l'état ; la vitre de SpaceCraft n'en a pas. */
    public static PaintColor couleur(BlockState s) {
        return s.hasProperty(PaintColor.PROPERTY) ? s.getValue(PaintColor.PROPERTY) : PaintColor.NONE;
    }

    /** Contour (numéro de SpaceCraft) de ce que la vitre pose sur ce côté de sa case : 0 = rien, 1 = toute la face. */
    public static int contour(BlockState s, Direction cote) {
        return s.getBlock() instanceof WindowBlock ? ShapeProfiles.FULL : ArmorShapeBlock.profile(s, cote);
    }

    /** « devant », posée du côté d de « s », cache-t-elle toute la face que « s » a de ce côté ? */
    public static boolean couvre(BlockState devant, BlockState s, Direction d) {
        int face = contour(s, d);
        return face != ShapeProfiles.NONE && ShapeProfiles.covers(contour(devant, d.getOpposite()), face);
    }
}
