package fr.spacedeco.mixin;

import com.spacecraft.ship.physics.BlockMass;
import fr.spacedeco.neon.Neon;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un tube de verre ne pèse presque rien : sans ça, SpaceCraft compterait tout le rectangle qui l'entoure comme du verre plein. */
@Mixin(BlockMass.class)
abstract class BlockMassMixin {
	@Unique
	private static final double spacedeco$NEON_KG = 8;

	@Inject(method = "estimate", at = @At("HEAD"), cancellable = true)
	private static void spacedeco$lightNeons(BlockState state, CallbackInfoReturnable<Double> result) {
		if (state.getBlock() instanceof Neon) {
			result.setReturnValue(spacedeco$NEON_KG);
		}
	}
}
