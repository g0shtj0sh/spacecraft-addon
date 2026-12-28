package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintTransfer;
import com.spacecraft.blueprint.UploadedBlueprints;
import com.spacecraft.network.payload.BlueprintUploadPayload;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.plans.PlansServeur;
import fr.scaddons.creatif.reglages.Tetes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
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

    /** Plan renvoyé alors que sa copie du serveur a perdu ses parties mobiles : SpaceCraft garderait l'ancienne, on la retire avant. */
    @Inject(method = "write", at = @At("HEAD"))
    private static void sca$remplacerCopieAbimee(ServerPlayer player, InteractionHand hand, BlueprintData data, byte[] encoded,
                                                 CallbackInfoReturnable<BlueprintTransfer.Outcome> cir) {
        Tetes recues = Tetes.de(data);
        if (recues == null || recues.perdues()) return;
        UploadedBlueprints depot = UploadedBlueprints.get(player.level().getServer());
        if (!depot.contains(data.id())) return;
        Tetes rangees = depot.load(data.id()).map(Tetes::de).orElse(null);
        if (rangees != null && rangees.perdues() && depot.remove(data.id())) Creatif.log("plan « " + data.name() + " » : copie sans parties mobiles remplacée");
    }
}
