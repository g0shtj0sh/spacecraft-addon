package fr.scaddons.creatif.mixin;

import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConveyorComponentSource;
import com.spacecraft.tools.ShipToolBlockEntity;
import fr.scaddons.creatif.Creatif;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Soudeuse de vaisseau créative : soude 1000x plus vite (≈ instantané). */
@Mixin(targets = "com.spacecraft.tools.ShipWelder")
public abstract class ShipWelderMixin {
    @Unique private static boolean sca$fast;

    @Inject(method = "work", at = @At("HEAD"))
    private static void sca$start(ShipToolBlockEntity tool, GridContext context, ConveyorComponentSource source, double power,
                                 CallbackInfoReturnable<?> cir) {
        sca$fast = Creatif.is(tool);
    }

    @ModifyArg(method = "work", at = @At(value = "INVOKE",
        target = "Lcom/spacecraft/grid/construction/ConstructionService;weld(Lcom/spacecraft/grid/GridContext;Lnet/minecraft/core/BlockPos;Lcom/spacecraft/grid/construction/ComponentSource;F)Lcom/spacecraft/grid/construction/ConstructionRules$WeldResult;"),
        index = 3)
    private static float sca$points(float points) {
        return sca$fast ? points * 1000.0F : points;
    }
}
