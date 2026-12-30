package fr.scaddons.creatif.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.scaddons.creatif.client.depanneur.DepanneurClient;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.ScrollWheelHandler;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Dépanneur en main, Maj + molette : panne suivante, la case de la barre ne change pas. */
@Mixin(MouseHandler.class)
public abstract class DepanneurMoletteMixin {
	@WrapOperation(method = "onScroll", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"))
	private Vector2i sca$panne(ScrollWheelHandler molette, double x, double y, Operation<Vector2i> original) {
		Vector2i crans = original.call(molette, x, y);
		int n = crans.y == 0 ? -crans.x : crans.y;
		return n != 0 && DepanneurClient.molette(n) ? new Vector2i() : crans;
	}
}
