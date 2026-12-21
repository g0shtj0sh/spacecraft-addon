package fr.spacemenu.mixin;

import fr.spacemenu.MenuColors;
import fr.spacemenu.TitleLayout;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
abstract class AbstractButtonMixin {
	/** Les boutons de l'écran titre prennent le style du mod : fond sombre, bord et barre ambre au survol. */
	@Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
	private void spaceMenu$flatStyle(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		AbstractWidget self = (AbstractWidget) (Object) this;
		if (!TitleLayout.isStyled(self)) {
			return;
		}
		int x0 = self.getX();
		int y0 = self.getY();
		int x1 = self.getRight();
		int y1 = self.getBottom();
		boolean lit = self.active && self.isHoveredOrFocused();
		int edge = !self.active ? MenuColors.EDGE_DARK : lit ? MenuColors.AMBER : MenuColors.EDGE;
		graphics.fill(x0, y0, x1, y1, edge);
		graphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, lit ? MenuColors.PANEL_HOVER : MenuColors.PANEL);
		if (lit) {
			graphics.fill(x0, y0, x0 + 2, y1, MenuColors.AMBER);
		}
		ci.cancel();
	}
}
