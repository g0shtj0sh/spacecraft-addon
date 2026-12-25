package fr.scaddons.resizer.client.mixin;

import com.spacecraft.client.construction.ConstructionGhostRenderer;
import fr.scaddons.resizer.client.Apercu;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** L'aperçu d'un seul bloc laisse la place à celui de la pièce entière. */
@Mixin(value = ConstructionGhostRenderer.class, remap = false)
abstract class ApercuMixin {
    @Inject(method = "collect", at = @At("HEAD"), cancellable = true)
    private static void scresizer$piece(LevelRenderContext contexte, CallbackInfo ci) {
        if (Apercu.dessiner(contexte)) ci.cancel();
    }
}
