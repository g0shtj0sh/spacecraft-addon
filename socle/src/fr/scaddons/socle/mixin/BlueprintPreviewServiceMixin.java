package fr.scaddons.socle.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.api.BlueprintMarketApi;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPreviewService;
import com.spacecraft.network.payload.BlueprintPreviewShowPayload;
import fr.scaddons.socle.plan.MarquesPlanPayload;
import fr.scaddons.socle.plan.Plans;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aperçu d'un plan envoyé à un joueur : ses marques partent juste avant, même vides (si son jeu sait les lire). */
@Mixin(BlueprintPreviewService.class)
public abstract class BlueprintPreviewServiceMixin {
    @Inject(method = "show", at = @At(value = "INVOKE",
        target = "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking;send(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"))
    private static void socle$marques(ServerPlayer player, int slot, CallbackInfoReturnable<BlueprintMarketApi.Preview> cir,
                                      @Local BlueprintPreviewShowPayload payload) {
        BlueprintData plan = payload.contents();
        if (plan != null && ServerPlayNetworking.canSend(player, MarquesPlanPayload.TYPE))
            ServerPlayNetworking.send(player, new MarquesPlanPayload(plan.id(), Plans.de(plan)));
    }
}
