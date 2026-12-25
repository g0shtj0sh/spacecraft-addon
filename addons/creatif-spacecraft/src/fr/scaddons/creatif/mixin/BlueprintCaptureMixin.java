package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintCapture;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.reglages.CapturePlan;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vaisseau enregistré en plan : les réglages de ses blocs suivent (noms, groupes, actions…), ses parties mobiles et ses contenus aussi. */
@Mixin(BlueprintCapture.class)
public abstract class BlueprintCaptureMixin {
    @Inject(method = "prepare", at = @At("RETURN"))
    private static void creatif$reglages(ServerPlayer player, ShipEntity ship, String name, CallbackInfoReturnable<BlueprintCapture.Prepared> cir) {
        if (cir.getReturnValue().data() == null) return;
        try {
            CapturePlan.completer(player, ship, cir.getReturnValue().data());
        } catch (RuntimeException e) { // le plan reste bon, sans réglages
            Creatif.log("plan : réglages non copiés (" + e + ")");
        }
    }
}
