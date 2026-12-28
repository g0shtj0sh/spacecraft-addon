package com.purescale.client.dlss;

import com.mojang.blaze3d.textures.GpuTexture;
import fr.scaddons.upscaler.moteur.Purescale;
import fr.scaddons.upscaler.moteur.Accord;
import fr.scaddons.upscaler.moteur.PurescaleNativeGuard;
import fr.scaddons.upscaler.moteur.Paquet;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class PurescaleFSR41 {
   private static boolean tried;
   private static boolean loaded;
   private static boolean available;
   private static String status = "Not initialized";
   private static long successfulFrames;

   private PurescaleFSR41() {
   }

   public static boolean ensureAvailable() {
      if (tried) {
         return available;
      }

      tried = true;
      Path dir = FabricLoader.getInstance().getGameDir().resolve("sc_upscaler_natifs");
      Path lib = dir.resolve("purescale_fsr41.dll");
      if (Accord.vulkan() || !Accord.fichiersSurs(Paquet.FSR41)) {
         status = "Native FSR 4.1 runtime not installed";
         return false;
      }

      try {
         String purescaleLib = lib.toAbsolutePath().toString();
         if (PurescaleNativeGuard.blocked(purescaleLib)) {
            throw new IllegalStateException("Disabled after a native crash on the previous launch");
         }

         System.load(purescaleLib);
         PurescaleNativeGuard.arm(purescaleLib);
         loaded = true;
         if (nAbiVersion() != 1) {
            status = "FSR bridge version mismatch";
            return false;
         }

         available = nInit(dir.toAbsolutePath().toString());
         status = nStatus();
         Purescale.LOGGER.info("[SC Upscaler] FSR 4.1 support: {} ({})", available, status);
      } catch (Throwable failure) {
         status = "FSR 4.1 initialization failed";
         Purescale.LOGGER.warn("[SC Upscaler] {}", status, failure);
      }

      return available;
   }

   public static String status() {
      return status;
   }

   public static long successfulFrames() {
      return successfulFrames;
   }

   public static boolean evaluate(
      GpuTexture color,
      GpuTexture depth,
      GpuTexture motion,
      GpuTexture output,
      int iw,
      int ih,
      int ow,
      int oh,
      float jx,
      float jy,
      float sharpness,
      float dt,
      float near,
      float far,
      float fov,
      boolean reset,
      boolean reversed
   ) {
      if (!ensureAvailable()) {
         return false;
      }

      int c = PurescaleDLSS.glId(color);
      int d = PurescaleDLSS.glId(depth);
      int m = PurescaleDLSS.glId(motion);
      int o = PurescaleDLSS.glId(output);
      if (c > 0 && d > 0 && m > 0 && o > 0) {
         try {
            boolean ok = nEvaluate(c, d, m, o, iw, ih, ow, oh, jx, jy, sharpness, dt, near, far, fov, reset, reversed);
            status = nStatus();
            if (ok) {
               successfulFrames++;
            } else {
               available = false;
               Accord.panne("FSR 4.1 : " + status);
            }

            return ok;
         } catch (Throwable failure) {
            available = false;
            status = "FSR 4.1 evaluation failed";
            Purescale.LOGGER.warn("[SC Upscaler] {}", status, failure);
            return false;
         }
      } else {
         status = "FSR 4.1 requires the OpenGL-to-D3D12 bridge";
         return false;
      }
   }

   public static void shutdown() {
      if (loaded) {
         try {
            nShutdown();
         } catch (Throwable var1) {
         }
      }

      available = false;
   }

   private static native int nAbiVersion();

   private static native boolean nInit(String var0);

   private static native String nStatus();

   private static native void nShutdown();

   private static native boolean nEvaluate(
      int var0,
      int var1,
      int var2,
      int var3,
      int var4,
      int var5,
      int var6,
      int var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      float var14,
      boolean var15,
      boolean var16
   );
}
