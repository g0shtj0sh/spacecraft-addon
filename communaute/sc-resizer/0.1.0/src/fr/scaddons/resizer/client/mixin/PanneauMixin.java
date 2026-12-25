package fr.scaddons.resizer.client.mixin;

import com.spacecraft.client.construction.ConstructionHud;
import fr.scaddons.resizer.client.ModeTaille;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pendant le réglage, le panneau de l'outil cacherait la pièce et donnerait le coût d'un seul bloc : le nôtre le remplace. */
@Mixin(value = ConstructionHud.class, remap = false)
abstract class PanneauMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void scresizer$cache(GuiGraphicsExtractor g, DeltaTracker t, CallbackInfo ci) {
        if (ModeTaille.ouvert()) ci.cancel();
    }
}
