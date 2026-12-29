package com.spacecraftcombat.mixin;

import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.physics.BlockMass;
import com.spacecraftcombat.content.BuildCosts;
import com.spacecraftcombat.content.CombatBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Masse des blocs de l'addon ; sans cela, le mod l'estimerait au volume du bloc. */
@Mixin(BlockMass.class)
abstract class BlockMassMixin {
	@Inject(method = "of", at = @At("HEAD"), cancellable = true)
	private static void combat$mass(BlockState state, CallbackInfoReturnable<Double> info) {
		if (state.getBlock() instanceof CombatBlock block) {
			info.setReturnValue(BuildCosts.of(block.id()).massKg() / MultiCellBlock.cells(state));
		}
	}
}
