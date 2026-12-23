package fr.scaddons.horizon.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.scaddons.horizon.client.FonduDH;
import fr.scaddons.horizon.client.MasqueDH;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Distant Horizons facultatif : voir FonduDH. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.postProcessing.fade.GlDhVanillaFadeShader", remap = false)
public abstract class FonduDhGlMixin {
    @ModifyExpressionValue(method = "onApplyUniforms", at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderUtil;getNearClipPlaneInBlocks()F"))
    private float sc_horizon$garderVaisseau(float original) {
        return FonduDH.planProche(original, true);
    }

    @Inject(method = "onApplyUniforms", at = @At("TAIL"))
    private void sc_horizon$boites(CallbackInfo ci) {
        MasqueDH.envoyer();
    }
}
