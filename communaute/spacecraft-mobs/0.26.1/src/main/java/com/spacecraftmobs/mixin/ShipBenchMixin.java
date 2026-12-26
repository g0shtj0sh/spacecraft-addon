package com.spacecraftmobs.mixin;

import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.network.payload.ShipInteractPayload;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.interact.ShipInteractionRules;
import com.spacecraft.ship.interact.ShipInteractionService;
import com.spacecraftmobs.Inhibitor;
import com.spacecraftmobs.Olivine;
import com.spacecraftmobs.WeaponBench;
import com.spacecraftmobs.compat.BenchPower;
import com.spacecraftmobs.compat.Inhibitors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** À bord d'un vaisseau, SpaceCraft ne transmet le clic qu'à ses propres blocs : l'établi d'arme et l'inhibiteur sont ajoutés ici. */
@Mixin(ShipInteractionService.class)
abstract class ShipBenchMixin {
	@Inject(method = "use", at = @At("HEAD"), cancellable = true, require = 0)
	private static void spacecraftMobs$bench(ServerPlayer player, ShipEntity ship, BlockPos pos, ShipInteractPayload payload, CallbackInfo info) {
		BlockState clicked = ship.getBlockState(pos);

		if (clicked.getBlock() instanceof Inhibitor && !ShipInteractionRules.suppressesBlockUse(player)) {
			if (ship.gridContext().canInteract(player, pos))
				Inhibitors.open(player, ship, pos);

			info.cancel();
			return;
		}

		if (!(clicked.getBlock() instanceof WeaponBench) || ShipInteractionRules.suppressesBlockUse(player))
			return;

		GridContext grid = ship.gridContext();
		info.cancel();

		if (!BuildStage.isOperational(clicked)) {
			ConstructibleBehaviour.notFunctionalMessage(grid, clicked, MultiCellBlock.mainOf(clicked, pos), player);
			return;
		}

		WeaponBench.open(player, user -> !ship.isRemoved() && grid.getBlockState(pos).getBlock() instanceof WeaponBench && BuildStage.isOperational(grid.getBlockState(pos)) && grid.canInteract(user, pos), () -> BenchPower.aboard(grid));
	}

	@Unique
	private static int spacecraftMobs$fuel;

	@Inject(method = "breakBlock", at = @At("HEAD"), require = 0)
	private static void spacecraftMobs$beforeBreak(ServerPlayer player, ShipEntity ship, BlockPos pos, BlockState state, CallbackInfo info) {
		spacecraftMobs$fuel = state.getBlock() instanceof Inhibitor ? Inhibitors.fuel(ship, pos) : 0;
	}

	/** Cassé à bord, l'inhibiteur rend son olivine, comme au sol. */
	@Inject(method = "breakBlock", at = @At("RETURN"), require = 0)
	private static void spacecraftMobs$afterBreak(ServerPlayer player, ShipEntity ship, BlockPos pos, BlockState state, CallbackInfo info) {
		if (spacecraftMobs$fuel > 0 && !(ship.getBlockState(pos).getBlock() instanceof Inhibitor)) {
			Vec3 at = ship.getTransform().toWorld(Vec3.atCenterOf(pos));
			Containers.dropItemStack(ship.level(), at.x, at.y, at.z, new ItemStack(Olivine.RAW, spacecraftMobs$fuel));
		}

		spacecraftMobs$fuel = 0;
	}
}
