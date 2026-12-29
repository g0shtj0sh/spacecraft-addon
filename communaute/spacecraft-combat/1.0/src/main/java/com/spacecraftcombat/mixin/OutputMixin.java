package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.SolarPanelBlockEntity;
import com.spacecraft.content.blockentity.power.HydrogenEngineBlockEntity;
import com.spacecraft.content.blockentity.power.ReactorBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Avaries des producteurs : puissance disponible réduite, donc carburant réduit d'autant. */
@Mixin({ReactorBlockEntity.class, HydrogenEngineBlockEntity.class, SolarPanelBlockEntity.class})
abstract class OutputMixin {
	@ModifyReturnValue(method = "availableOutput", at = @At("RETURN"))
	private double combat$output(double output) {
		return output * ModuleState.efficiency((SEBlockEntity) (Object) this);
	}
}
