package fr.scaddons.creatif.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.scaddons.creatif.client.BatonClient;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.ScrollWheelHandler;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Molette en portant un vaisseau : distance ou rotation, la case de la barre ne change pas. Les écrans et la vue orbitale de SpaceCraft passent avant. */
@Mixin(MouseHandler.class)
public abstract class MoletteMixin {
    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"))
    private Vector2i sca$baton(ScrollWheelHandler molette, double x, double y, Operation<Vector2i> original) {
        Vector2i crans = original.call(molette, x, y);
        int n = crans.y == 0 ? -crans.x : crans.y;
        return n != 0 && BatonClient.molette(n) ? new Vector2i() : crans;
    }
}
