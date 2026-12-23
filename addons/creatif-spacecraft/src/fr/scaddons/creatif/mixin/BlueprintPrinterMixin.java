package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPrinter;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.reglages.PoseReglages;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Plan imprimé (/blueprint print, Blueprint créatif) : ses réglages reviennent sur les blocs, avant leur premier tick. */
@Mixin(BlueprintPrinter.class)
public abstract class BlueprintPrinterMixin {
    @Inject(method = "print", at = @At("RETURN"))
    private static void creatif$reglages(ServerLevel level, BlueprintData plan, BlueprintPrinter.Placement placement, BlueprintPrinter.Request request,
                                       CallbackInfoReturnable<BlueprintPrinter.Result> cir) {
        if (!(cir.getReturnValue() instanceof BlueprintPrinter.Result.Printed p)) return;
        try {
            PoseReglages.vaisseau(p.ship(), plan, placement, request.owner(), request.ownerName()).dire(request.actor());
        } catch (RuntimeException e) { // le vaisseau est posé : il reste, sans réglages
            Creatif.log("plan « " + plan.name() + " » : réglages non remis (" + e + ")");
        }
    }
}
