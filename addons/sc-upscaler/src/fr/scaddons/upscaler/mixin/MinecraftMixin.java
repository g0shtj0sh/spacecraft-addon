package fr.scaddons.upscaler.mixin;

import com.purescale.client.dlss.PurescaleDLSS;
import fr.scaddons.upscaler.moteur.PurescaleDLSSG;
import com.purescale.client.dlss.PurescaleFSR41;
import fr.scaddons.upscaler.moteur.PurescaleRenderer;
import fr.scaddons.upscaler.moteur.PurescaleTerrainLod;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
   @Inject(method = "runTick", at = @At("HEAD"))
   private void sc_upscaler$nativeFgBegin(CallbackInfo ci) {
      PurescaleRenderer.limitGpuQueue((Minecraft)(Object)this);
      PurescaleRenderer.dlssgBeginFrame();
   }

   @Inject(method = "close", at = @At("HEAD"))
   private void sc_upscaler$shutdownNatives(CallbackInfo ci) {
      PurescaleTerrainLod.close();
      PurescaleRenderer.releaseGpuQueue();
      PurescaleRenderer.restoreNativePresentationSettings();
      PurescaleDLSS.shutdown();
      PurescaleFSR41.shutdown();
      PurescaleDLSSG.shutdown();
   }

   @Inject(method = "runTick", at = @At("TAIL"))
   private void sc_upscaler$nativeFgPresentEnd(CallbackInfo ci) {
      PurescaleRenderer.dlssgEndFrame();
   }
}
