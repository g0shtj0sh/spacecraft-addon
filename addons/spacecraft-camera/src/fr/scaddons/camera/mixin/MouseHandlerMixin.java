package fr.scaddons.camera.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.scaddons.camera.VueLibre;
import fr.scaddons.camera.Zoom;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.ScrollWheelHandler;
import net.minecraft.client.player.LocalPlayer;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Priorité haute : la vue libre passe avant la souris de SpaceCraft, et la laisse intacte quand elle est inactive. */
@Mixin(value = MouseHandler.class, priority = 1500)
abstract class MouseHandlerMixin {
    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void sc_camera$souris(LocalPlayer joueur, double x, double y, Operation<Void> suite) {
        double lenteur = Zoom.souris();
        if (!VueLibre.souris(x * lenteur, y * lenteur)) suite.call(joueur, x * lenteur, y * lenteur);
    }

    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"))
    private Vector2i sc_camera$zoom(ScrollWheelHandler molette, double x, double y, Operation<Vector2i> suite) {
        if (Zoom.prendMolette()) {
            Vector2i crans = molette.onMouseScroll(x, y);
            Zoom.molette(crans.y == 0 ? -crans.x : crans.y);
            return new Vector2i();
        }
        if (!VueLibre.active() || !VueLibre.zoomTenu()) return suite.call(molette, x, y);
        Vector2i crans = molette.onMouseScroll(x, y);
        VueLibre.molette(crans.y == 0 ? -crans.x : crans.y);
        return new Vector2i();
    }
}
