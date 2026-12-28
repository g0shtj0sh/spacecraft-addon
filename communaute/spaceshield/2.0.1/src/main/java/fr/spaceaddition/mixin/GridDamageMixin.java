package fr.spaceaddition.mixin;

import com.spacecraft.grid.construction.GridDamage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.collision.ShipImpact;
import fr.spaceaddition.cloak.HitWatch;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Les collisions. */
@Mixin(GridDamage.class)
abstract class GridDamageMixin {
	@ModifyVariable(method = "queueImpacts", at = @At("HEAD"), argsOnly = true)
	private static List<ShipImpact> spaceaddition$seen(List<ShipImpact> impacts, ShipEntity ship) {
		if (!ship.level().isClientSide() && !impacts.isEmpty()) {
			HitWatch.crash(ship, impacts);
		}
		return impacts;
	}
}
