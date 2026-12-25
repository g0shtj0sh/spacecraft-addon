package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.joint.JointHeads;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.reglages.PoseReglages;
import fr.scaddons.creatif.reglages.PoseTetes;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Plan imprimé (/blueprint print, Blueprint créatif) : ses réglages reviennent sur les blocs, avant leur premier tick. */
@Mixin(BlueprintPrinter.class)
public abstract class BlueprintPrinterMixin {
    /** Coque acceptée, pas encore créée : les parties mobiles sont contrôlées à leur tour, un refus ne laisse rien. */
    @Inject(method = "print", cancellable = true, at = @At(value = "INVOKE",
        target = "Lcom/spacecraft/ship/ShipEntity;create(Lnet/minecraft/server/level/ServerLevel;Lcom/spacecraft/ship/storage/ShipBlockStorage;Lnet/minecraft/core/BlockPos;)Lcom/spacecraft/ship/ShipEntity;"))
    private static void creatif$parties(ServerLevel level, BlueprintData plan, BlueprintPrinter.Placement placement, BlueprintPrinter.Request request,
                                        CallbackInfoReturnable<BlueprintPrinter.Result> cir) {
        BlueprintPrinter.Result.Refused refus = PoseTetes.preparer(level, plan, placement, request);
        if (refus != null) cir.setReturnValue(refus);
    }

    /** Une base dont la partie est dans le plan la reçoit, au lieu d'une tête nue. */
    @WrapOperation(method = "print", at = @At(value = "INVOKE",
        target = "Lcom/spacecraft/ship/joint/JointHeads;spawnFree(Lcom/spacecraft/content/blockentity/mech/JointBaseBlockEntity;Lcom/spacecraft/grid/GridContext;)Lcom/spacecraft/ship/joint/JointHeads$Result;"))
    private static JointHeads.Result creatif$monter(JointBaseBlockEntity base, GridContext context, Operation<JointHeads.Result> suite) {
        return PoseTetes.monter(base, context.ship().orElse(null) instanceof ShipEntity s ? s : null) ? JointHeads.Result.SPAWNED : suite.call(base, context);
    }

    @Inject(method = "print", at = @At("RETURN"))
    private static void creatif$reglages(ServerLevel level, BlueprintData plan, BlueprintPrinter.Placement placement, BlueprintPrinter.Request request,
                                       CallbackInfoReturnable<BlueprintPrinter.Result> cir) {
        try {
            if (cir.getReturnValue() instanceof BlueprintPrinter.Result.Printed p) {
                PoseReglages.vaisseau(p.ship(), plan, placement, request).dire(request.actor());
            }
        } catch (RuntimeException e) { // le vaisseau est posé : il reste, sans réglages
            Creatif.log("plan « " + plan.name() + " » : réglages non remis (" + e + ")");
        } finally {
            PoseTetes.finir();
        }
    }
}
