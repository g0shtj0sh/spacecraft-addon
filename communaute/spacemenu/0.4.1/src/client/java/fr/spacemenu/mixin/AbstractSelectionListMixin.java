package fr.spacemenu.mixin;

import fr.spacemenu.MenuColors;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(AbstractSelectionList.class)
abstract class AbstractSelectionListMixin {
	/** L'élément choisi dans une liste (monde, serveur, langue…) : contour ambre au lieu du blanc. */
	@ModifyVariable(method = "extractSelection", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int spaceMenu$outline(int color) {
		return color == -1 ? MenuColors.AMBER : MenuColors.EDGE;
	}

	/** Et le fond de l'élément choisi en bleu nuit au lieu du noir. */
	@ModifyArg(method = "extractSelection", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 1), index = 4)
	private int spaceMenu$inside(int color) {
		return 0xD0141A2C;
	}
}
