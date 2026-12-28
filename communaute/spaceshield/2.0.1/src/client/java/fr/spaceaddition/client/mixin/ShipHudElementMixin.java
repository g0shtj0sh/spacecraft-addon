package fr.spaceaddition.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.client.hud.ShipHudElement;
import fr.spaceaddition.client.CloakHud;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ajoute le camouflage sous le panneau du vaisseau, là où ce panneau finit vraiment. */
@Mixin(ShipHudElement.class)
abstract class ShipHudElementMixin {
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lcom/spacecraft/client/hud/HudPalette;panel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/network/chat/Component;)V"))
	private void spaceaddition$cloak(GuiGraphicsExtractor graphics, Font font, int x, int y, int height, Component title, Operation<Void> original) {
		original.call(graphics, font, x, y, height, title);
		CloakHud.draw(graphics, font, x, y + height);
	}
}
