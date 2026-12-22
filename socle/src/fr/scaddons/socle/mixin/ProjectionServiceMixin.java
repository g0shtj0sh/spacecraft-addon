package fr.scaddons.socle.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectionService;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ComponentSource;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.socle.SocleMonde;
import fr.scaddons.socle.SocleVaisseau;
import fr.scaddons.socle.plan.Plans;
import fr.scaddons.socle.plan.PoseReglages;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Construction d'après une projection (à la main ou par une soudeuse) : le bloc posé reçoit les marques de sa case
 * du plan (la couleur suit). Le violet (bloc créatif) seulement si la pose est créative (matériaux infinis).
 */
@Mixin(ProjectionService.class)
public abstract class ProjectionServiceMixin {
    @Inject(method = "place", at = @At("RETURN"))
    private static void socle$marques(GridContext context, BlockPos gridPos, ProjectionService.Buildable buildable, ComponentSource source,
                                        Player placer, ItemStack tool, CallbackInfoReturnable<ConstructionService.PlaceResult> cir) {
        if (cir.getReturnValue() == null || !cir.getReturnValue().placed() || context.level().isClientSide()) return;
        BlueprintData plan = buildable.entry().projector().plan();
        if (plan == null) return;
        try {
            PoseReglages.projete(context, gridPos, buildable.entry().projector(), buildable.entry().projection().transform(), placer).dire(placer);
        } catch (RuntimeException e) {
            fr.scaddons.socle.Socle.log("projection : réglages non remis (" + e + ")");
        }
        BlockPos planPos = buildable.entry().projection().transform().toPlan(gridPos);
        int v = Plans.pourPose(Plans.de(plan).get(planPos.asLong()), source.infinite());
        if (v == 0) return;
        List<BlockPos> cases = new ArrayList<>(MultiCellBlock.otherCells(gridPos, context.getBlockState(gridPos), context::getBlockState));
        cases.add(gridPos);
        if (context.isShip()) {
            if (context.ship().orElse(null) instanceof ShipEntity ship) SocleVaisseau.setBrut(ship, cases, v);
        } else if (context.level() instanceof ServerLevel level) {
            for (BlockPos c : cases) SocleMonde.setBrut(level, c, v);
        }
    }
}
