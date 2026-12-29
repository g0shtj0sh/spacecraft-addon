package com.spacecraftcombat.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraftcombat.content.BuildCosts;
import com.spacecraftcombat.content.CombatBlock;
import com.spacecraftcombat.content.CombatContent;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute les blocs de l'addon à la palette de construction ; la liste native n'a pas d'entrée publique. */
@Mixin(ConstructionDefinitions.class)
abstract class ConstructionDefinitionsMixin {
	@Shadow
	private static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float seconds) {
		throw new AssertionError();
	}

	@Inject(method = "declare", at = @At("TAIL"))
	private static void combat$declare(CallbackInfo info) {
		CombatContent.blocks().forEach((id, block) -> {
			BuildCosts.Cost cost = BuildCosts.of(id);
			if (cost == null) {
				throw new IllegalStateException("coût de construction absent : " + id);
			}
			ConstructionDefinitions.Category category = switch (block.role()) {
				case DEVICE -> ConstructionDefinitions.Category.SHIP;
				case GENERATOR -> ConstructionDefinitions.Category.ENERGY;
				default -> ConstructionDefinitions.Category.WEAPONS;
			};
			ConstructionDefinitions.Builder builder = define(block, category, cost.seconds());
			for (int i = 0; i < cost.parts().size(); i++) {
				BuildCosts.Part part = cost.parts().get(i);
				if (i == cost.critical()) {
					builder.critical(part.item(), part.count());
				} else {
					builder.with(part.item(), part.count());
				}
			}
		});
	}
}
