package fr.spacemenu.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.spacemenu.MenuColors;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LoadingOverlay.class)
abstract class LoadingOverlayMixin {
	/**
	 * Minecraft lit la couleur de fond (rouge, ou noire avec l'option « fond sombre ») à chaque image :
	 * on la remplace par le bleu nuit, en gardant la transparence des fondus.
	 */
	@ModifyExpressionValue(
		method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I")
	)
	private int spaceMenu$nightBackground(int original) {
		return MenuColors.LOADING_BACKGROUND;
	}
}
