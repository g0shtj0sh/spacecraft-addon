package fr.spaceaddition.client.mixin;

import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.client.Cloaks;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Avec SpaceDeco : les champs de force d'un vaisseau camouflé disparaissent avec lui. */
@Pseudo
@Mixin(targets = "fr.spacedeco.client.FieldPanels")
abstract class ForceFieldsMixin {
	@Inject(method = "aboard", at = @At("HEAD"), cancellable = true, require = 0)
	private static void spaceaddition$hide(ShipEntity ship, long tick, CallbackInfoReturnable<List<?>> cir) {
		if (Cloaks.veiled(ship)) {
			cir.setReturnValue(List.of());
		}
	}
}
