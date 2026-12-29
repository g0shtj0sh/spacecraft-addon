package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Avaries d'un propulseur : poussée et demande réduites ensemble. Le réglage du joueur ne change pas. */
@Mixin(ThrusterBlockEntity.class)
abstract class ThrusterMixin {
	@ModifyReturnValue(method = "powerLimit", at = @At("RETURN"))
	private double combat$thrust(double limit) {
		return limit * ModuleState.efficiency((SEBlockEntity) (Object) this);
	}
}
