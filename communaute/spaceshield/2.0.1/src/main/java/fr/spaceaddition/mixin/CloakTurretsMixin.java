package fr.spaceaddition.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.TurretBlockEntity;
import com.spacecraft.combat.TurretTargeting;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.cloak.CloakBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Les tourelles ne visent plus un vaisseau camouflé, ni ceux qui sont à bord. */
@Mixin(TurretTargeting.class)
abstract class CloakTurretsMixin {
	@ModifyReturnValue(method = "admitsShip", at = @At("RETURN"))
	private static boolean spaceaddition$ship(boolean admits, ServerLevel level, TurretBlockEntity turret, Shooter shooter, ShipEntity ship) {
		return admits && !CloakBlockEntity.hidden(ship);
	}

	@ModifyReturnValue(method = "admits", at = @At("RETURN"))
	private static boolean spaceaddition$crew(boolean admits, ServerLevel level, TurretBlockEntity turret, Shooter shooter, LivingEntity entity) {
		return admits && !CloakBlockEntity.hidden(entity);
	}
}
