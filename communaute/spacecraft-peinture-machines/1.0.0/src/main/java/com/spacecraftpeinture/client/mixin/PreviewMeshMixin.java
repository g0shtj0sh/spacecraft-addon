// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.client.preview.PreviewMesh;
import com.spacecraft.client.render.connected.PaintedPart;
import com.spacecraft.paint.Paint;
import com.spacecraftpeinture.client.ModelePeignable;
import java.util.List;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Aperçu 3D d'un plan : les machines y gardent leur peinture. */
@Mixin(value = PreviewMesh.class, remap = false)
abstract class PreviewMeshMixin {
	@WrapOperation(method = "lambda$build$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;collectParts(Lnet/minecraft/util/RandomSource;Ljava/util/List;)V"))
	private static void peinture$machine(BlockStateModel model, RandomSource random, List<BlockStateModelPart> parts, Operation<Void> original,
		@Local(argsOnly = true) BlueprintData plan, @Local(argsOnly = true, ordinal = 1) int x, @Local(argsOnly = true, ordinal = 2) int y,
		@Local(argsOnly = true, ordinal = 3) int z) {
		int paint = model instanceof ModelePeignable ? plan.getPaint(x, y, z) : Paint.NONE;
		if (Paint.isPainted(paint)) {
			parts.add(((ModelePeignable) model).peint(paint, new BlockPos(x, y, z)));
		} else {
			original.call(model, random, parts);
		}
	}

	@WrapOperation(method = "lambda$build$0", at = @At(value = "INVOKE", target = "Lcom/spacecraft/client/preview/PreviewMesh;tint(Lnet/minecraft/client/resources/model/geometry/BakedQuad;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/color/block/BlockColors;)I"))
	private static int peinture$couleur(BakedQuad quad, BlockState state, BlockColors colors, Operation<Integer> original,
		@Local(ordinal = 0) BlockStateModelPart part) {
		return part instanceof PaintedPart painted ? painted.color(quad) : original.call(quad, state, colors);
	}
}
