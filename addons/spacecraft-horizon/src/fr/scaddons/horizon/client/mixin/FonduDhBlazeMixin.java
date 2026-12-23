package fr.scaddons.horizon.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.scaddons.horizon.client.FonduDH;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Distant Horizons facultatif : voir FonduDH. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.render.blaze.postProcessing.BlazeVanillaFadeRenderer", remap = false)
public abstract class FonduDhBlazeMixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderUtil;getNearClipPlaneInBlocks()F"))
    private float sc_horizon$garderVaisseau(float original) {
        return FonduDH.planProche(original, false);
    }
}
