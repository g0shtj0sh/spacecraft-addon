package fr.scaddons.upscaler.moteur;

import com.mojang.blaze3d.opengl.GlSampler;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuSampler;
import java.util.IdentityHashMap;
import java.util.Map;
import org.lwjgl.opengl.GL33;

public final class PurescaleTerrainLod {
   private static final int MAX_SAMPLERS = 8;
   private static final Map<GlSampler, PurescaleTerrainLod.BiasedSampler> samplers = new IdentityHashMap<>();
   private static float bias;

   private PurescaleTerrainLod() {
   }

   /** Plus la valeur est basse, plus la texture est détaillée et plus elle peut scintiller. Version douce : la moitié de l'écart de taille, sans supplément. */
   static float biais(int renderWidth, int outputWidth, float extra, boolean doux) {
      if (!Float.isFinite(extra)) {
         extra = -0.5F;
      }

      float scaleBias = (float)(Math.log((double)renderWidth / outputWidth) / Math.log(2.0));
      return doux ? scaleBias * 0.5F : Math.max(-2.0F, scaleBias + Math.clamp(extra, -1.5F, 0.5F));
   }

   static void begin(int renderWidth, int outputWidth, float extra, boolean doux) {
      if (renderWidth > 0 && renderWidth < outputWidth) {
         bias = biais(renderWidth, outputWidth, extra, doux);
      } else {
         end();
      }
   }

   static void end() {
      bias = 0.0F;
   }

   public static GpuSampler forTerrain(GpuSampler original) {
      if (!(Math.abs(bias) < 0.01F) && original instanceof GlSampler gl && !gl.isClosed()) {
         PurescaleTerrainLod.BiasedSampler cached = samplers.get(gl);
         if (cached == null) {
            samplers.entrySet().removeIf(entry -> {
               if (!entry.getKey().isClosed()) {
                  return false;
               }

               entry.getValue().sampler().close();
               return true;
            });
            if (samplers.size() >= 8) {
               return original;
            }

            GlSampler copy = (GlSampler)RenderSystem.getDevice()
               .createSampler(gl.getAddressModeU(), gl.getAddressModeV(), gl.getMinFilter(), gl.getMagFilter(), gl.getMaxAnisotropy(), gl.getMaxLod());
            cached = new PurescaleTerrainLod.BiasedSampler(copy, 0.0F);
         }

         if (cached.value() != bias) {
            GL33.glSamplerParameterf(cached.sampler().getId(), 34049, bias);
            cached = new PurescaleTerrainLod.BiasedSampler(cached.sampler(), bias);
            samplers.put(gl, cached);
         }

         return cached.sampler();
      } else {
         return original;
      }
   }

   public static void close() {
      end();

      for (PurescaleTerrainLod.BiasedSampler sampler : samplers.values()) {
         sampler.sampler().close();
      }

      samplers.clear();
   }

   private record BiasedSampler(GlSampler sampler, float value) {
   }
}
