package fr.spaceaddition.client.mixin;

import com.spacecraft.client.ship.ClientThrust;
import com.spacecraft.client.ship.ThrusterSparks;
import fr.spaceaddition.client.Cloaks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Les étincelles des réacteurs ne trahissent pas un vaisseau camouflé. */
@Mixin(ThrusterSparks.class)
abstract class ThrusterSparksMixin {
	@Inject(method = "ship", at = @At("HEAD"), cancellable = true)
	private void spaceaddition$hide(ClientThrust.TickedShip ticked, CallbackInfo ci) {
		if (Cloaks.veiled(ticked.ship())) {
			ci.cancel();
		}
	}
}
