package fr.scaddons.creatif.client.mixin;

import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.client.BatonClient;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un bâton qui porte éclaire les personnages et les objets proches. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void sca$lumiere(Entity e, float pt, CallbackInfoReturnable<Integer> r) {
        if (BatonClient.sombre() || e instanceof ShipEntity) return;
        int avant = r.getReturnValueI(), apres = BatonClient.eclairer(avant, e.getEyePosition(pt));
        if (apres != avant) r.setReturnValue(apres);
    }
}
