package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Avaries d'une batterie : débits réduits, énergie stockée intacte. */
@Mixin(BatteryBlockEntity.class)
abstract class BatteryMixin {
	@ModifyReturnValue(method = {"maxInput", "maxOutput"}, at = @At("RETURN"))
	private double combat$flow(double flow) {
		return flow * ModuleState.efficiency((SEBlockEntity) (Object) this);
	}
}
