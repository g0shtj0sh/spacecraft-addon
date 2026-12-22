package fr.scaddons.socle.client.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.client.preview.BlueprintPreviewClient;
import com.spacecraft.network.payload.BlueprintPreviewShowPayload;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.SocleVaisseau;
import fr.scaddons.socle.client.Hologramme;
import fr.scaddons.socle.plan.Plans;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aperçu d'un plan envoyé par le serveur (boutique…) : ses marques, reçues juste avant, sont rendues au plan. */
@Mixin(BlueprintPreviewClient.class)
public abstract class BlueprintPreviewClientMixin {
    @Inject(method = "onShow", at = @At("HEAD"))
    private static void socle$marques(BlueprintPreviewShowPayload payload, CallbackInfo ci) {
        BlueprintData plan = payload.contents();
        if (plan == null) return;
        Marques m = Hologramme.duPlan(plan.id());
        if (m != null) SocleVaisseau.poser(Plans.stockage(plan), m);
    }
}
