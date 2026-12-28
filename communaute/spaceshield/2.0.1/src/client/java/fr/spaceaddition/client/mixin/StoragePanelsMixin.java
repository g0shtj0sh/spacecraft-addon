package fr.spaceaddition.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.client.Cloaks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Avec SpaceStorage : les écrans du stockage central s'éteignent dans un vaisseau camouflé. */
@Pseudo
@Mixin(targets = "fr.spacestorage.client.StoragePanels")
abstract class StoragePanelsMixin {
	@ModifyExpressionValue(method = "collect", require = 0, at = @At(value = "INVOKE", ordinal = 0,
		target = "Lnet/minecraft/world/level/block/state/BlockState;getValue(Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/lang/Comparable;"))
	private static Comparable<?> spaceaddition$hide(Comparable<?> lit, @Local ShipEntity ship) {
		return ship != null && Cloaks.veiled(ship) ? Boolean.FALSE : lit;
	}
}
