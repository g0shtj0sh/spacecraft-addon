package fr.scaddons.horizon.client.mixin;

import fr.scaddons.horizon.client.Brume;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class BrumePreparerMixin {
    @Inject(method = "updateBuffer(Lnet/minecraft/client/renderer/fog/FogData;)V", at = @At("TAIL"))
    private void sc_horizon$brume(FogData fog, CallbackInfo ci) {
        Brume.preparer((FogRenderer) (Object) this, fog);
    }
}
