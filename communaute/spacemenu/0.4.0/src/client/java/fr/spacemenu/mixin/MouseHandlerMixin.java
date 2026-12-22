package fr.spacemenu.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.Window;
import fr.spacemenu.TitleScaling;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	/** L'écran titre agrandi reçoit la souris à sa propre échelle : survols et clics tombent juste. */
	@ModifyReturnValue(method = "getScaledXPos(Lcom/mojang/blaze3d/platform/Window;D)D", at = @At("RETURN"))
	private static double spaceMenu$scaleX(double x, Window window, double raw) {
		return x / TitleScaling.factor();
	}

	@ModifyReturnValue(method = "getScaledYPos(Lcom/mojang/blaze3d/platform/Window;D)D", at = @At("RETURN"))
	private static double spaceMenu$scaleY(double y, Window window, double raw) {
		return y / TitleScaling.factor();
	}
}
