package com.spacecraftcombat.mixin;

import com.spacecraft.combat.WeaponSettings;
import com.spacecraftcombat.data.CombatConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mode « auto » : armes actives aussi en multijoueur. Les modes « on » et « off » choisis par un administrateur ne changent pas. */
@Mixin(WeaponSettings.class)
abstract class WeaponSettingsMixin {
	@Inject(method = "active(ZZ)Z", at = @At("HEAD"), cancellable = true)
	private static void combat$multiplayer(boolean dedicated, boolean published, CallbackInfoReturnable<Boolean> info) {
		if (WeaponSettings.mode == WeaponSettings.Mode.AUTO && CombatConfig.options().multiplayerWeapons()) {
			info.setReturnValue(true);
		}
	}
}
