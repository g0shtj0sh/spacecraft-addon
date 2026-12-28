package fr.spacedeco.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.item.PaintGunItem;
import com.spacecraft.grid.GridContext;
import fr.spacedeco.neon.BigNeonBlock;
import fr.spacedeco.trap.TrapBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un seul coup de pistolet peint toute la trappe, ou tout le grand néon. */
@Mixin(PaintGunItem.class)
abstract class PaintGunItemMixin {
	@WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
		target = "Lcom/spacecraft/grid/GridContext;setPaint(Lnet/minecraft/core/BlockPos;I)Z"))
	private boolean spacedeco$paintWholeTrap(GridContext context, BlockPos pos, int paint, Operation<Boolean> original) {
		BlockState state = context.getBlockState(pos);
		if (!(state.getBlock() instanceof TrapBlock) && !(state.getBlock() instanceof BigNeonBlock)) {
			return original.call(context, pos, paint);
		}
		boolean changed = false;
		for (BlockPos cell : FootprintBlock.cells(state, pos)) {
			if (context.getBlockState(cell).getBlock() == state.getBlock()) {
				changed |= original.call(context, cell, paint);
			}
		}
		return changed;
	}
}
