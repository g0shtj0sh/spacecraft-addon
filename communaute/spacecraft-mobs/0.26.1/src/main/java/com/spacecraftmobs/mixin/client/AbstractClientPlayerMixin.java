package com.spacecraftmobs.mixin.client;

import com.spacecraftmobs.client.laser.LaserClient;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom en visant avec le fusil laser. */
@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
	@Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
	private void spacecraftMobs$zoom(boolean firstPerson, float effect, CallbackInfoReturnable<Float> info) {
		float aim = firstPerson ? LaserClient.aim((AbstractClientPlayer)(Object)this, 1) : 0;

		if (aim > 0)
			info.setReturnValue(info.getReturnValue() * (1 - 0.35f * aim));
	}
}
