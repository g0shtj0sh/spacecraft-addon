package fr.scaddons.resizer.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.scaddons.resizer.client.ModeTaille;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.ScrollWheelHandler;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** La molette change la taille quand une flèche est visée ; sinon elle garde son rôle (barre, zoom). */
@Mixin(value = MouseHandler.class, remap = false, priority = 1500)
abstract class MoletteMixin {
    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"))
    private Vector2i scresizer$taille(ScrollWheelHandler molette, double x, double y, Operation<Vector2i> suite) {
        if (!ModeTaille.prendLaMolette()) return suite.call(molette, x, y);
        ModeTaille.cran(molette.onMouseScroll(x, y).y);
        return new Vector2i();
    }
}
