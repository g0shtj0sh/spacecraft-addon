package fr.scaddons.upscaler.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.purescale.client.dlss.PurescaleOpenGLFG;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.mojang.blaze3d.opengl.GlSurface", remap = false)
public class GlSurfaceMixin {
   @Inject(method = "present", at = @At("HEAD"), cancellable = true, remap = false)
   private void sc_upscaler$dxgiPresent(CallbackInfo ci) {
      if (PurescaleOpenGLFG.usesDxgiPresentation()) {
         Minecraft mc = Minecraft.getInstance();
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         if (PurescaleOpenGLFG.present(target.getColorTexture(), target.width, target.height, mc.options.enableVsync().get())) {
            ci.cancel();
         }
      }
   }
}
