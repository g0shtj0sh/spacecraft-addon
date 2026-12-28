package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectionService;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ComponentSource;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.marque.MarquesMonde;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import fr.scaddons.creatif.reglages.Plans;
import fr.scaddons.creatif.reglages.PoseReglages;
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
    private static void creatif$marques(GridContext context, BlockPos gridPos, ProjectionService.Buildable buildable, ComponentSource source,
                                        Player placer, ItemStack tool, CallbackInfoReturnable<ConstructionService.PlaceResult> cir) {
        if (cir.getReturnValue() == null || !cir.getReturnValue().placed() || context.level().isClientSide()) return;
        BlueprintData plan = buildable.entry().projector().plan();
        if (plan == null) return;
        try {
            PoseReglages.projete(context, gridPos, buildable.entry().projector(), buildable.entry().projection(), placer).dire(placer);
        } catch (RuntimeException e) {
            fr.scaddons.creatif.Creatif.log("projection : réglages non remis (" + e + ")");
        }
        BlockPos planPos = buildable.entry().projection().transform().toPlan(gridPos);
        int v = source.infinite() ? MarquesVaisseau.de(Plans.stockage(plan, buildable.entry().projection().index())).get(planPos.asLong()) : 0;
        if (v == 0) return;
        List<BlockPos> cases = new ArrayList<>(MultiCellBlock.otherCells(gridPos, context.getBlockState(gridPos), context::getBlockState));
        cases.add(gridPos);
        if (context.isShip()) {
            if (context.ship().orElse(null) instanceof ShipEntity ship) MarquesVaisseau.setBrut(ship, cases, v);
        } else if (context.level() instanceof ServerLevel level) {
            for (BlockPos c : cases) MarquesMonde.setBrut(level, c, v);
        }
    }
}
