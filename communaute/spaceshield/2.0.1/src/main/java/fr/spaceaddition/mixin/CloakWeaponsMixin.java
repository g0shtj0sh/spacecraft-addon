package fr.spaceaddition.mixin;

import com.spacecraft.combat.AbstractWeaponBlockEntity;
import com.spacecraft.combat.MissileEntity;
import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.TurretTargeting;
import com.spacecraft.combat.WeaponService;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.cloak.CloakBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tirer fait tomber le camouflage. */
@Mixin(WeaponService.class)
abstract class CloakWeaponsMixin {
	@Inject(method = "fire(Lnet/minecraft/server/level/ServerLevel;Lcom/spacecraft/grid/GridContext;Lcom/spacecraft/combat/AbstractWeaponBlockEntity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lcom/spacecraft/combat/Shooter;Lcom/spacecraft/combat/TurretTargeting$Target;)Lcom/spacecraft/combat/MissileEntity;",
		at = @At("HEAD"))
	private static void spaceaddition$reveal(ServerLevel level, GridContext context, AbstractWeaponBlockEntity weapon, Vec3 muzzle, Vec3 dir, Vec3 carried, Shooter shooter,
		TurretTargeting.Target guidance, CallbackInfoReturnable<MissileEntity> info) {
		if (context.ship().orElse(null) instanceof ShipEntity ship) {
			CloakBlockEntity.fired(ship);
		}
	}
}
