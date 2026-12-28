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
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.function.Function;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Plan imprimé (/blueprint print, Blueprint créatif) : ses réglages reviennent sur les blocs, avant leur premier tick. */
@Mixin(BlueprintPrinter.class)
public abstract class BlueprintPrinterMixin {
    /** Plan accepté, rien de créé : les parties mobiles gardées par Creatif sont contrôlées à leur tour, un refus ne laisse rien. */
    @Inject(method = "create", cancellable = true, at = @At("HEAD"))
    private static void creatif$parties(ServerLevel level, BlueprintData plan, BlueprintPrinter.Placement placement, BlueprintPrinter.Request request,
                                        BoundingBox box, List<?> layouts, CallbackInfoReturnable<BlueprintPrinter.Result> cir) {
        BlueprintPrinter.Result.Refused refus = PoseTetes.preparer(level, plan, placement, request);
        if (refus != null) cir.setReturnValue(refus);
    }

    /** Une base dont nous tenons la partie la reçoit, au lieu d'une tête nue. */
    @WrapOperation(method = "addHead", at = @At(value = "INVOKE", target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object creatif$monter(Function<?, ?> tete, Object contexte, Operation<Object> suite, @Local(argsOnly = true) JointBaseBlockEntity base) {
        ShipEntity porteur = ((GridContext) contexte).ship().orElse(null) instanceof ShipEntity s ? s : null;
        return PoseTetes.monter(base, porteur) ? JointHeads.Result.SPAWNED : suite.call(tete, contexte);
    }

    @Inject(method = "print", at = @At("RETURN"))
    private static void creatif$reglages(ServerLevel level, BlueprintData plan, BlueprintPrinter.Placement placement, BlueprintPrinter.Request request,
                                       CallbackInfoReturnable<BlueprintPrinter.Result> cir) {
        try {
            if (cir.getReturnValue() instanceof BlueprintPrinter.Result.Printed p) {
                PoseReglages.vaisseau(p, PoseTetes.entier(plan), placement, request).dire(request.actor());
            }
        } catch (RuntimeException e) { // le vaisseau est posé : il reste, sans réglages
            Creatif.log("plan « " + plan.name() + " » : réglages non remis (" + e + ")");
        } finally {
            PoseTetes.finir();
        }
    }
}
