package fr.spaceaddition.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.SensorBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import fr.spaceaddition.cloak.CloakBlockEntity;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Les capteurs ne sentent plus un vaisseau camouflé ; à bord, ils marchent comme avant. */
@Mixin(SensorBlockEntity.class)
abstract class CloakSensorsMixin {
	@WrapOperation(method = "scan", at = @At(value = "INVOKE", target = "Lcom/spacecraft/ship/ShipManager;intersecting(Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
	private List<ShipEntity> spaceaddition$ships(ShipManager manager, AABB box, Operation<List<ShipEntity>> original) {
		List<ShipEntity> found = original.call(manager, box);
		return found.stream().anyMatch(CloakBlockEntity::hidden) ? found.stream().filter(ship -> !CloakBlockEntity.hidden(ship)).toList() : found;
	}

	@ModifyReturnValue(method = "accepts", at = @At("RETURN"))
	private boolean spaceaddition$crew(boolean accepts, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) GridContext context) {
		return accepts && (!CloakBlockEntity.hidden(entity) || context.ship().orElse(null) instanceof ShipEntity own && CloakBlockEntity.of(own) != null);
	}
}
