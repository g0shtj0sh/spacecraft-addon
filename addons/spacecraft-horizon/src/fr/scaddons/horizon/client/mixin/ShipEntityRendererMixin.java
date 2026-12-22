package fr.scaddons.horizon.client.mixin;

import com.spacecraft.client.render.ship.ShipEntityRenderer;
import com.spacecraft.client.render.ship.ShipRenderState;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.horizon.client.Lointains;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lecture seule : savoir si le VRAI vaisseau est vraiment dessiné sur cette image. */
@Mixin(value = ShipEntityRenderer.class, remap = false)
public abstract class ShipEntityRendererMixin {
    @Inject(method = "extract(Lcom/spacecraft/ship/ShipEntity;Lcom/spacecraft/client/render/ship/ShipRenderState;F)V", at = @At("TAIL"), require = 1)
    private void sc_horizon$vu(ShipEntity ship, ShipRenderState state, float partiel, CallbackInfo ci) {
        if (!state.sections.isEmpty() || state.inherited != null) Lointains.vraiDessine(ship.getUUID());
    }
}
