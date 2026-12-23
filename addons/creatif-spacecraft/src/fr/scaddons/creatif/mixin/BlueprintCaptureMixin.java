package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintCapture;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.reglages.Reglages;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vaisseau enregistré en plan : les réglages de ses blocs suivent (noms, groupes, actions…). */
@Mixin(BlueprintCapture.class)
public abstract class BlueprintCaptureMixin {
    @Inject(method = "prepare", at = @At("RETURN"))
    private static void creatif$reglages(ServerPlayer player, ShipEntity ship, String name, CallbackInfoReturnable<BlueprintCapture.Prepared> cir) {
        if (cir.getReturnValue().data() == null) return;
        try {
            int perdues = Reglages.capturer(ship, cir.getReturnValue().data());
            if (perdues > 0) player.sendSystemMessage(Component.translatableWithFallback("message.sc_creatif.plan.lost_targets",
                "Plan : %s action(s) visaient un bloc hors de ce vaisseau, elles ne sont pas gardées.", perdues));
            if (perdues < 0) player.sendSystemMessage(Component.translatableWithFallback("message.sc_creatif.plan.too_big",
                "Plan : trop de réglages pour un seul plan. Les blocs sont enregistrés, pas leurs réglages."));
        } catch (RuntimeException e) { // le plan reste bon, sans réglages
            Creatif.log("plan : réglages non copiés (" + e + ")");
        }
    }
}
