package fr.spacedeco.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.client.render.ship.ShipMeshBuilder;
import fr.spacedeco.client.neon.NeonModel;
import fr.spacedeco.client.trap.TrapModel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** À bord, un bloc est dessiné sans savoir où il est : une trappe prend ici le dessin de sa finition et sa lumière, un néon se raccorde à ses voisins. */
@Mixin(ShipMeshBuilder.class)
abstract class ShipMeshBuilderMixin {
	@WrapOperation(method = "build", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock("
		+ "Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;"
		+ "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"))
	private void spacedeco$finish(ModelBlockRenderer renderer, BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockPos pos,
		BlockState state, BlockStateModel model, long seed, Operation<Void> original) {
		if (model instanceof TrapModel trap) {
			original.call(renderer, trap.lit(output, level, pos), x, y, z, level, pos, state, trap.in(level, pos, state), seed);
		} else if (model instanceof NeonModel neon) {
			original.call(renderer, output, x, y, z, level, pos, state, neon.in(level, pos), seed);
		} else {
			original.call(renderer, output, x, y, z, level, pos, state, model, seed);
		}
	}
}
