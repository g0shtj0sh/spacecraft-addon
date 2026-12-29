package com.spacecraftcombat.mixin;

import com.spacecraft.blueprint.composition.BlockRole;
import com.spacecraft.blueprint.composition.BlockRoles;
import com.spacecraftcombat.SpaceCraftCombat;
import com.spacecraftcombat.content.CombatBlock;
import com.spacecraftcombat.content.CombatContent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Range les blocs de l'addon dans la composition des plans. */
@Mixin(BlockRoles.class)
abstract class BlockRolesMixin {
	@Inject(method = "of(Ljava/lang/String;Ljava/lang/String;)Lcom/spacecraft/blueprint/composition/BlockRole;", at = @At("HEAD"), cancellable = true)
	private static void combat$role(String namespace, String path, CallbackInfoReturnable<BlockRole> info) {
		if (SpaceCraftCombat.MOD_ID.equals(namespace)) {
			CombatBlock block = CombatContent.block(path);
			if (block != null) {
				info.setReturnValue(switch (block.role()) {
					case DEVICE -> BlockRole.CONTROL;
					case GENERATOR -> BlockRole.POWER;
					default -> BlockRole.WEAPONS;
				});
			}
		}
	}
}
