package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.combat.FireCadence;
import com.spacecraft.combat.TurretBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Avaries d'une tourelle native : la perte se partage entre cadence et rotation, racine carrée de l'efficacité pour chacune. */
@Mixin(TurretBlockEntity.class)
abstract class TurretMixin {
	@Unique
	private long combat$lastShot = Long.MIN_VALUE;

	@Unique
	private double combat$share() {
		return Math.sqrt(ModuleState.efficiency((SEBlockEntity) (Object) this));
	}

	@WrapOperation(method = "combatTick", at = @At(value = "INVOKE", target = "Lcom/spacecraft/combat/FireCadence;ready(J)Z"))
	private boolean combat$ready(FireCadence cadence, long now, Operation<Boolean> original) {
		if (!original.call(cadence, now)) {
			return false;
		}
		double share = combat$share();
		return share >= 1 || combat$lastShot == Long.MIN_VALUE || now < combat$lastShot
			|| share > 0 && now - combat$lastShot >= Math.ceil(cadence.cooldownTicks() / share - 1e-9);
	}

	@WrapOperation(method = "combatTick", at = @At(value = "INVOKE", target = "Lcom/spacecraft/combat/FireCadence;fired(J)V"))
	private void combat$fired(FireCadence cadence, long now, Operation<Void> original) {
		combat$lastShot = now;
		original.call(cadence, now);
	}

	@ModifyArg(method = "combatTick", at = @At(value = "INVOKE", target = "Lcom/spacecraft/combat/TurretAim;step(Lcom/spacecraft/combat/TurretAim$Angles;Lcom/spacecraft/combat/TurretAim$Angles;DD)Lcom/spacecraft/combat/TurretAim$Angles;"),
		index = 2)
	private double combat$turn(double step) {
		return step * combat$share();
	}
}
