package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Avaries du générateur : recharge ralentie, capacité et absorption intactes. */
@Mixin(ShieldGeneratorBlockEntity.class)
abstract class ShieldGeneratorMixin {
	@ModifyReturnValue(method = "perTick", at = @At("RETURN"))
	private double combat$recharge(double rate) {
		return rate * ModuleState.efficiency((SEBlockEntity) (Object) this);
	}
}
