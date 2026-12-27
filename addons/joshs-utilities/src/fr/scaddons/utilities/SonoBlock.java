package fr.scaddons.utilities;
import com.spacecraft.access.AccessRules;
import com.spacecraft.grid.GridContext;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Station de la Sono : un clic sur le micro le prend ou le raccroche, un clic ailleurs ouvre l'écran. */
public class SonoBlock extends ModuleBlock {
    public SonoBlock(Properties p) { super(p, SonoEntite::new, Raccord.AUCUN, 8); }
    @Override public InteractionResult useInGrid(GridContext c, BlockState s, BlockPos p, Player j, BlockHitResult h) {
        if (!j.isSecondaryUseActive() && j instanceof ServerPlayer sj && c.isFunctional(p) && c.getBlockEntity(p) instanceof SonoEntite e && surMicro(c, facing(s), p, j, h.getLocation())) { if (AccessRules.checkAccess(j, c, p)) e.micro(sj); return InteractionResult.SUCCESS; }
        return super.useInGrid(c, s, p, j, h);
    }
    /** Le berceau du micro occupe le tiers gauche du modèle, à mi-profondeur : on prolonge le regard du bord du bloc jusque-là. */
    static boolean surMicro(GridContext c, Direction face, BlockPos p, Player j, Vec3 clic) {
        Vec3 u = Vec3.atLowerCornerOf((face.getAxis().isVertical() ? Direction.WEST : face.getCounterClockWise()).getUnitVec3i()), n = Vec3.atLowerCornerOf(face.getUnitVec3i()), d = clic.subtract(Vec3.atCenterOf(p)); double cote = d.dot(u);
        Vec3 regard = j.getLookAngle(); double vers = regard.dot(c.toWorldDir(n)); if (vers < -.3) cote += Math.clamp(regard.dot(c.toWorldDir(u)) * d.dot(n) / -vers, -.35, .35);
        return cote > .165;
    }
}
