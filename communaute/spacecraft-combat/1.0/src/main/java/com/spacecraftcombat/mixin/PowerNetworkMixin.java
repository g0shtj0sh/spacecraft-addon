package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerNetwork;
import com.spacecraft.grid.power.PowerReport;
import com.spacecraftcombat.power.PowerDirector;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Fuite, réserve, relais et profils : des demandes plafonnées avant le calcul, qui reste celui de SpaceCraft. */
@Mixin(PowerNetwork.class)
abstract class PowerNetworkMixin {
	@Unique
	private @Nullable PowerDirector combat$plan;

	@WrapMethod(method = "resolve(DJ)Lcom/spacecraft/grid/power/PowerReport;")
	private PowerReport combat$resolve(double dtHours, long now, Operation<PowerReport> original) {
		combat$plan = dtHours > 0 ? PowerDirector.plan((PowerNetwork) (Object) this, dtHours) : null;
		try {
			PowerReport report = original.call(dtHours, now);
			if (combat$plan != null) {
				combat$plan.finish();
			}
			return report;
		} finally {
			combat$plan = null;
		}
	}

	@WrapOperation(method = "resolve(DJ)Lcom/spacecraft/grid/power/PowerReport;",
		at = @At(value = "INVOKE", target = "Lcom/spacecraft/grid/power/PowerConsumer;demand()D"))
	private double combat$demand(PowerConsumer consumer, Operation<Double> original) {
		return combat$plan == null ? original.call(consumer) : combat$plan.demand(consumer);
	}

	@WrapOperation(method = "resolve(DJ)Lcom/spacecraft/grid/power/PowerReport;",
		at = @At(value = "INVOKE", target = "Lcom/spacecraft/grid/power/PowerConsumer;onPowerSupplied(D)V"))
	private void combat$supply(PowerConsumer consumer, double satisfaction, Operation<Void> original) {
		original.call(consumer, combat$plan == null ? satisfaction : combat$plan.satisfaction(consumer, satisfaction));
	}
}
