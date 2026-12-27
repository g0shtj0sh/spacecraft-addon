package fr.scaddons.utilities.client.mixin;
import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.client.render.ship.*;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.utilities.client.Camouflage;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value = ShipEntityRenderer.class, remap = false)
public class RenduVaisseau {
    @Inject(method = "extract", at = @At("TAIL"))
    private void ju$lire(ShipEntity v, ShipRenderState s, float p, CallbackInfo ci) { ((Camouflage.Porteur) s).ju$camo(Camouflage.etat(v)); }
    @Inject(method = "submit(Lcom/spacecraft/client/render/ship/ShipRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
    private void ju$cacher(ShipRenderState s, PoseStack pile, SubmitNodeCollector c, CameraRenderState cam, CallbackInfo ci) { if (Camouflage.soumettre(s, pile, c, cam)) ci.cancel(); }
}
