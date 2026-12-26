package com.spacecraftmobs.mixin;

import com.spacecraft.content.item.ConstructionSelection;
import com.spacecraft.content.item.ConstructionToolItem;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraftmobs.WeaponBench;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** L'outil de construction pose toujours la case principale : si l'établi se place par sa moitié gauche, on lui donne la droite. */
@Mixin(ConstructionToolItem.class)
abstract class ConstructionToolMixin {
	@Inject(method = "placement", at = @At("RETURN"), cancellable = true, require = 1)
	private static void spacecraftMobs$main(Block block, BlockPlaceContext context, ConstructionSelection selection, CallbackInfoReturnable<MultiCellBlock.Cell> info) {
		MultiCellBlock.Cell cell = info.getReturnValue();

		if (cell != null && cell.state().getBlock() instanceof WeaponBench bench)
			info.setReturnValue(new MultiCellBlock.Cell(bench.mainCell(cell.state(), cell.pos()), bench.mainStateOf(cell.state())));
	}
}
