package fr.sctoolui.mixin;

import fr.sctoolui.ScToolUi;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Tout changement d'écran passe ici : la touche, l'outil en main et les autres addons ouvrent donc tous le nouveau menu. */
@Mixin(Gui.class)
abstract class GuiMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private @Nullable Screen sctoolui$replace(@Nullable Screen next) {
		return ScToolUi.replace(next);
	}
}
