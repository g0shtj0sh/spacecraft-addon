package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.spacecraft.content.blockentity.MachineBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.life.GasGeneratorBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Avaries des machines : cadence réduite comme par un courant plus faible. */
@Mixin({MachineBlockEntity.class, GasGeneratorBlockEntity.class})
abstract class MachineMixin {
	@ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lcom/spacecraft/grid/power/SuppliedPower;get(J)D"))
	private double combat$rate(double supplied) {
		return supplied * ModuleState.efficiency((SEBlockEntity) (Object) this);
	}
}
