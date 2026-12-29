package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.content.blockentity.ship.GyroscopeBlockEntity;
import com.spacecraft.ship.control.ShipControlState;
import com.spacecraft.ship.control.ShipController;
import com.spacecraftcombat.bridge.ControlBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Avaries des gyroscopes : le couple total suit l'efficacité moyenne de ceux qui tournent. */
@Mixin(ShipController.class)
abstract class ShipControllerMixin {
	@ModifyReturnValue(method = "capacities", at = @At("RETURN"))
	private static double combat$torque(double torque, @Local(argsOnly = true) ShipControlState control) {
		return torque * ControlBridge.gyroscopeEfficiency(control);
	}
}
