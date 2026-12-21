package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintTransfer;
import com.spacecraft.network.payload.BlueprintUploadPayload;
import fr.scaddons.creatif.plans.PlansServeur;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * L'envoi d'un plan du PC (BlueprintUploadPayload) n'accepte qu'un plan VIERGE en main. Un Blueprint créatif peut être
 * réécrit : on accepte aussi un Blueprint créatif déjà écrit (BlueprintItem.write remplace simplement la référence).
 * Tout le reste (limites, quotas, décodage, stockage) reste celui de SpaceCraft.
 */
@Mixin(BlueprintTransfer.class)
public abstract class BlueprintTransferMixin {
    @Inject(method = "checkTarget", at = @At("HEAD"), cancellable = true)
    private static void sca$planCreatifReinscriptible(ServerPlayer player, BlueprintUploadPayload.Target target,
                                                      CallbackInfoReturnable<BlueprintTransfer.Outcome> cir) {
        if (target instanceof BlueprintUploadPayload.Target.Hand hand && PlansServeur.estPlanCreatif(player.getItemInHand(hand.hand()))) {
            cir.setReturnValue(null);
        }
    }
}
