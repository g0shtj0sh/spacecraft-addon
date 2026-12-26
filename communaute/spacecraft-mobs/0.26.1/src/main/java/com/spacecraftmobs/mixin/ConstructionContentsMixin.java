package com.spacecraftmobs.mixin;

import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftmobs.Inhibitor;
import com.spacecraftmobs.Olivine;
import com.spacecraftmobs.compat.Inhibitors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Démonté ou détruit à bord, l'inhibiteur rend son olivine. Au sol, c'est InhibitorBlockEntity qui la lâche. */
@Mixin(ConstructionService.class)
abstract class ConstructionContentsMixin {
	@Inject(method = "takeContents", at = @At("RETURN"), require = 1)
	private static void spacecraftMobs$take(GridContext grid, BlockPos pos, CallbackInfoReturnable<List<ItemStack>> info) {
		spacecraftMobs$fuel(grid, pos, info.getReturnValue(), true);
	}

	@Inject(method = "peekContents", at = @At("RETURN"), require = 1)
	private static void spacecraftMobs$peek(GridContext grid, BlockPos pos, CallbackInfoReturnable<List<ItemStack>> info) {
		spacecraftMobs$fuel(grid, pos, info.getReturnValue(), false);
	}

	@Unique
	private static void spacecraftMobs$fuel(GridContext grid, BlockPos pos, List<ItemStack> contents, boolean take) {
		if (!grid.isShip() || !(grid.getBlockState(pos).getBlock() instanceof Inhibitor) || !(grid.ship().orElse(null) instanceof ShipEntity ship))
			return;

		Inhibitors.Aboard tank = new Inhibitors.Aboard(ship, pos);
		int fuel = tank.fuel();

		if (fuel > 0) {
			contents.add(new ItemStack(Olivine.RAW, fuel));

			if (take)
				tank.store(0, 0);
		}
	}
}
