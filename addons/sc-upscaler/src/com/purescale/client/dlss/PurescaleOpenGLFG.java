package com.purescale.client.dlss;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import fr.scaddons.upscaler.moteur.Purescale;
import fr.scaddons.upscaler.moteur.Accord;
import fr.scaddons.upscaler.moteur.PurescaleNativeGuard;
import fr.scaddons.upscaler.moteur.Paquet;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFWNativeWin32;

public final class PurescaleOpenGLFG {
   private static boolean tried;
   private static boolean available;
   private static boolean loaded;
   private static int currentFrame;
   private static boolean dxgiPresentation;
   private static String message = "OpenGL bridge not initialized";

   public static void beginFrame() {
      currentFrame++;
   }

   public static boolean installed() {
      return !Accord.vulkan() && !PurescaleDLSS.pontCharge() && Accord.fichiersSurs(Paquet.DLSS_FG);
   }

   public static boolean ensureAvailable() {
      if (!tried && !installed()) {
         return false;
      }

      if (!tried) {
         tried = true;

         try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("sc_upscaler_natifs");
            String purescaleLib = dir.resolve("purescale_opengl_fg.dll").toAbsolutePath().toString();
            if (PurescaleNativeGuard.blocked(purescaleLib)) {
               throw new IllegalStateException("Disabled after a native crash on the previous launch");
            }

            System.load(purescaleLib);
            PurescaleNativeGuard.arm(purescaleLib);
            loaded = true;
            if (nAbiVersion() != 3) {
               throw new IllegalStateException("OpenGL FG ABI mismatch");
            }

            Minecraft mc = Minecraft.getInstance();
            long hwnd = GLFWNativeWin32.glfwGetWin32Window(mc.getWindow().handle());
            RenderTarget target = mc.gameRenderer.mainRenderTarget();
            available = hwnd != 0L && nInit(dir.resolve("dlssgl").toAbsolutePath().toString(), hwnd, target.width, target.height);
            message = nStatus();
            Purescale.LOGGER.info("[SC Upscaler] OpenGL SR/FG: {}", message);
            if (!available) {
               nShutdown();
            }
         } catch (Throwable t) {
            Purescale.LOGGER.error("[SC Upscaler] OpenGL SR/FG initialization failed", t);
         }
      }

      return available;
   }

   public static boolean isAvailable() {
      return available;
   }

   public static boolean isFGAvailable() {
      return available && (nCapabilities() & 2) != 0;
   }

   public static boolean usesDxgiPresentation() {
      return available && dxgiPresentation;
   }

   public static boolean options(int mode, int count) {
      boolean ok = available && nOptions(mode, count);
      if (ok && mode != 0) {
         dxgiPresentation = true;
      } else if (ok && mode == 0) {
         dxgiPresentation = false;
      }

      return ok;
   }

   public static boolean constants(float[] c, float x, float y, boolean reverse, boolean reset, int frame) {
      return available && nConstants(c, x, y, reverse, reset, currentFrame);
   }

   public static boolean tag(GpuTexture d, GpuTexture m, GpuTexture h, GpuTexture u, int rw, int rh, int cw, int ch, int frame) {
      return available
         && h != null
         && u != null
         && nTag(PurescaleDLSS.glId(d), PurescaleDLSS.glId(m), PurescaleDLSS.glId(h), PurescaleDLSS.glId(u), rw, rh, cw, ch, currentFrame);
   }

   public static void marker(int marker, int frame) {
      if (available) {
         nMarker(marker, currentFrame);
      }
   }

   public static long[] state() {
      if (!available) {
         return null;
      }

      long[] s = new long[5];
      return nState(s) ? s : null;
   }

   public static boolean present(GpuTexture color, int w, int h, boolean vsync) {
      if (!available) {
         return false;
      }

      if (nPresent(PurescaleDLSS.glId(color), w, h, vsync)) {
         return true;
      }

      message = nStatus();
      Purescale.LOGGER.error("[SC Upscaler] OpenGL presentation failed: {}", message);
      shutdown();
      return false;
   }

   public static boolean sr(
      GpuTexture c,
      GpuTexture d,
      GpuTexture m,
      GpuTexture o,
      int iw,
      int ih,
      int ow,
      int oh,
      int mode,
      int preset,
      float jx,
      float jy,
      float[] camera,
      boolean reset,
      int frame,
      boolean reversed
   ) {
      return available
         && nSr(
            PurescaleDLSS.glId(c),
            PurescaleDLSS.glId(d),
            PurescaleDLSS.glId(m),
            PurescaleDLSS.glId(o),
            iw,
            ih,
            ow,
            oh,
            mode,
            preset,
            jx,
            jy,
            camera,
            reset,
            currentFrame,
            reversed
         );
   }

   public static void currentColorHint(GpuTexture hint) {
      if (available) {
         nCurrentColorHint(hint == null ? 0 : PurescaleDLSS.glId(hint));
      }
   }

   public static void shutdown() {
      if (available) {
         nShutdown();
         available = false;
      }

      dxgiPresentation = false;
   }

   public static String status() {
      return available && loaded ? nStatus() : message;
   }

   private static native int nAbiVersion();

   public static void currentColorHintId(int id) {
      if (available) {
         nCurrentColorHint(id);
      }
   }

   private static native void nCurrentColorHint(int var0);

   private static native int nCapabilities();

   private static native String nStatus();

   private static native boolean nInit(String var0, long var1, int var3, int var4);

   private static native void nShutdown();

   private static native boolean nOptions(int var0, int var1);

   private static native boolean nConstants(float[] var0, float var1, float var2, boolean var3, boolean var4, int var5);

   private static native boolean nTag(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int var8);

   private static native void nMarker(int var0, int var1);

   private static native boolean nState(long[] var0);

   private static native boolean nPresent(int var0, int var1, int var2, boolean var3);

   private static native boolean nSr(
      int var0,
      int var1,
      int var2,
      int var3,
      int var4,
      int var5,
      int var6,
      int var7,
      int var8,
      int var9,
      float var10,
      float var11,
      float[] var12,
      boolean var13,
      int var14,
      boolean var15
   );
}
