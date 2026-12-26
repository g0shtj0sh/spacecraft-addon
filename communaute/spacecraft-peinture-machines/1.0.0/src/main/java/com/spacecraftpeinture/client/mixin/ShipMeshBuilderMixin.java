// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.client.render.connected.PaintView;
import com.spacecraft.client.render.connected.PaintedPart;
import com.spacecraft.client.render.ship.ShipMeshBuilder;
import com.spacecraft.paint.Paint;
import com.spacecraftpeinture.client.ModelePeignable;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** À bord : la machine peinte prend la place de la nue, et le mod applique sa couleur comme pour une armure. */
@Mixin(value = ShipMeshBuilder.class, remap = false)
abstract class ShipMeshBuilderMixin {
	/** Remis à null par le mod avant chaque bloc. */
	@Shadow
	private @Nullable PaintedPart painted;

	@WrapOperation(method = "build", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"))
	private void peinture$machine(ModelBlockRenderer renderer, BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level,
		BlockPos pos, BlockState state, BlockStateModel model, long seed, Operation<Void> original) {
		BlockStateModel shown = model;
		if (model instanceof ModelePeignable machine) {
			PaintView view = PaintView.of(level);
			int paint = view == null ? Paint.NONE : view.paint(pos);
			if (Paint.isPainted(paint)) {
				painted = machine.peint(paint, pos);
				shown = new SingleVariant(painted);
			}
		}
		original.call(renderer, output, x, y, z, level, pos, state, shown, seed);
	}
}
