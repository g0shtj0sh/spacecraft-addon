package fr.spaceshield.mixin;

import com.spacecraft.combat.WeaponExplosions;
import fr.spaceshield.ShieldGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dit au bouclier que les blocs de Minecraft qui suivent sont touchés par un missile. */
@Mixin(WeaponExplosions.class)
abstract class WeaponExplosionsMixin {
	@Inject(method = "damageShip", at = @At("HEAD"))
	private static void spaceshield$begin(CallbackInfo ci) {
		ShieldGuard.blasting(true);
	}

	@Inject(method = "damageShip", at = @At("RETURN"))
	private static void spaceshield$end(CallbackInfo ci) {
		ShieldGuard.blasting(false);
	}
}
