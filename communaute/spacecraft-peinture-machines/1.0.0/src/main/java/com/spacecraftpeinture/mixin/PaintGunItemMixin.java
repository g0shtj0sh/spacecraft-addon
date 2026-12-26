// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.content.item.PaintGunItem;
import com.spacecraft.grid.GridContext;
import com.spacecraftpeinture.Peinture;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PaintGunItem.class, remap = false)
abstract class PaintGunItemMixin {
	/** Un coup de pistolet peint la machine entière, pas une seule de ses cases. */
	@WrapOperation(method = "serverTick", at = @At(value = "INVOKE", target = "Lcom/spacecraft/grid/GridContext;setPaint(Lnet/minecraft/core/BlockPos;I)Z"))
	private boolean peinture$entiere(GridContext grid, BlockPos pos, int paint, Operation<Boolean> original) {
		boolean changed = false;
		for (BlockPos cell : Peinture.cases(grid, pos)) {
			changed |= original.call(grid, cell, paint);
		}
		return changed;
	}

	@ModifyExpressionValue(method = "serverTick", at = @At(value = "CONSTANT", args = "stringValue=message.spacecraft.paint.not_paintable"))
	private String peinture$message(String key) {
		return "message." + Peinture.ID + ".not_paintable";
	}
}
