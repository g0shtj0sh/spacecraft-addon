package fr.scaddons.socle.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectionSync;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.plan.MarquesPlanPayload;
import fr.scaddons.socle.plan.Plans;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Envoi d'un plan au client pour l'hologramme du projecteur : ses marques partent juste avant (si le client sait les lire). */
@Mixin(ProjectionSync.class)
public abstract class ProjectionSyncMixin {
    @Inject(method = "sync", at = @At(value = "NEW", target = "com/spacecraft/network/payload/BlueprintContentsPayload"))
    private static void socle$marquesDuPlan(ServerPlayer player, CallbackInfo ci, @Local BlueprintData plan) {
        Marques m = Plans.de(plan);
        if (m != null && !m.isEmpty() && ServerPlayNetworking.canSend(player, MarquesPlanPayload.TYPE))
            ServerPlayNetworking.send(player, new MarquesPlanPayload(plan.id(), m));
    }
}
