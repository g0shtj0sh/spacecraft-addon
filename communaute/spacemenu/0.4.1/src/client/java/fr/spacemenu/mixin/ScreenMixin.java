package fr.spacemenu.mixin;

import fr.spacemenu.space.SpaceScene;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenMixin {
	@Shadow
	public int width;
	@Shadow
	public int height;

	/** Hors d'un monde, tous les menus ont l'espace en fond à la place du panorama de Minecraft. */
	@Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
	private void spaceMenu$space(GuiGraphicsExtractor graphics, float a, CallbackInfo ci) {
		SpaceScene.extract(graphics, this.width, this.height, this.width / 2, this.height / 2, false);
		ci.cancel();
	}
}
