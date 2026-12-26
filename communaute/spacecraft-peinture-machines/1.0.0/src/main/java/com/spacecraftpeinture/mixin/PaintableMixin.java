// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.spacecraft.paint.Paintable;
import com.spacecraftpeinture.Peinture;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** La règle de SpaceCraft, élargie : pistolet, commandes, sauvegarde, vaisseaux et plans la lisent tous ici. */
@Mixin(value = Paintable.class, remap = false)
abstract class PaintableMixin {
	@ModifyReturnValue(method = "accepts", at = @At("RETURN"))
	private static boolean peinture$machines(boolean accepted, BlockState state) {
		return accepted || state.is(Peinture.PEIGNABLES);
	}
}
