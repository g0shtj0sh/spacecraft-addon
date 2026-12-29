package com.spacecraftcombat.mixin;

import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.TurretBlockEntity;
import com.spacecraft.combat.TurretTargeting;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.data.CombatConfig;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mode combat strict : les tourelles natives ne visent plus les vaisseaux. Joueurs, monstres et autres cibles ne changent pas. */
@Mixin(TurretTargeting.class)
abstract class TurretTargetingMixin {
	@Inject(method = "admitsShip(Lnet/minecraft/server/level/ServerLevel;Lcom/spacecraft/combat/TurretBlockEntity;Lcom/spacecraft/combat/Shooter;Lcom/spacecraft/ship/ShipEntity;)Z",
		at = @At("HEAD"), cancellable = true)
	private static void combat$strict(ServerLevel level, TurretBlockEntity turret, Shooter shooter, ShipEntity ship, CallbackInfoReturnable<Boolean> info) {
		if (CombatConfig.options().strictTurrets()) {
			info.setReturnValue(false);
		}
	}
}
