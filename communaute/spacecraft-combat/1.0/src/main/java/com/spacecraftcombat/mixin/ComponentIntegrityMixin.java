package com.spacecraftcombat.mixin;

import com.spacecraft.core.definition.ComponentIntegrity;
import com.spacecraftcombat.content.CombatContent;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Le générateur créatif est son propre composant : sans cela, il n'aurait que les 10 PV d'un objet inconnu. */
@Mixin(ComponentIntegrity.class)
abstract class ComponentIntegrityMixin {
	@Inject(method = "of", at = @At("HEAD"), cancellable = true)
	private static void combat$creative(Item item, CallbackInfoReturnable<Float> info) {
		if (item == CombatContent.block(CombatContent.CREATIVE_GENERATOR).asItem()) {
			info.setReturnValue(1000F);
		}
	}
}
