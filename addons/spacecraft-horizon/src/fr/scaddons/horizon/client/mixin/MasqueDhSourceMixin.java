package fr.scaddons.horizon.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import fr.scaddons.horizon.client.MasqueDH;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Distant Horizons facultatif : voir MasqueDH. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShader", remap = false)
public abstract class MasqueDhSourceMixin {
    @ModifyReturnValue(method = "loadFile", at = @At("RETURN"))
    private static String sc_horizon$completer(String code, @Local(argsOnly = true) String chemin) {
        return MasqueDH.completer(chemin, code);
    }
}
