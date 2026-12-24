package fr.spaceshield.mixin;

import com.spacecraft.grid.construction.GridDamage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.collision.ShipImpact;
import fr.spaceshield.ShieldGuard;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Les collisions : le bouclier en prend sa part avant la coque et les passagers. */
@Mixin(GridDamage.class)
abstract class GridDamageMixin {
	@ModifyVariable(method = "queueImpacts", at = @At("HEAD"), argsOnly = true)
	private static List<ShipImpact> spaceshield$shield(List<ShipImpact> impacts, ShipEntity ship) {
		return ship.level().isClientSide() || impacts.isEmpty() ? impacts : ShieldGuard.crash(ship, impacts);
	}
}
