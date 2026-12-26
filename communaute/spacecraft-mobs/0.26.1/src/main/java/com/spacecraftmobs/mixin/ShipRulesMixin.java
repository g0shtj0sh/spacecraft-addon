package com.spacecraftmobs.mixin;

import com.spacecraft.ship.interact.ShipInteractionRules;
import com.spacecraftmobs.Inhibitor;
import com.spacecraftmobs.WeaponBench;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sans cela, le client n'envoie même pas le clic sur l'établi ou l'inhibiteur d'un vaisseau. Voir {@link ShipBenchMixin}. */
@Mixin(ShipInteractionRules.class)
abstract class ShipRulesMixin {
	@Inject(method = "isInteractive", at = @At("HEAD"), cancellable = true, require = 0)
	private static void spacecraftMobs$bench(BlockState state, CallbackInfoReturnable<Boolean> info) {
		if (state.getBlock() instanceof WeaponBench || state.getBlock() instanceof Inhibitor)
			info.setReturnValue(true);
	}
}
