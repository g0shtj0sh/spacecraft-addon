package com.purescale.client.dlss;

import com.mojang.blaze3d.textures.GpuTexture;
import fr.scaddons.upscaler.moteur.Purescale;
import fr.scaddons.upscaler.moteur.PurescaleConfig;
import fr.scaddons.upscaler.moteur.Accord;
import fr.scaddons.upscaler.moteur.PurescaleNativeGuard;
import fr.scaddons.upscaler.moteur.Paquet;
import java.io.File;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class PurescaleDLSS {
   private static final int MODE_OFF = 0;
   private static final int MODE_MAX_PERFORMANCE = 1;
   private static final int MODE_BALANCED = 2;
   private static final int MODE_MAX_QUALITY = 3;
   private static final int MODE_ULTRA_PERFORMANCE = 4;
   private static final int MODE_ULTRA_QUALITY = 5;
   private static final int MODE_DLAA = 6;
   private static final int EXPECTED_ABI = 4;
   private static final String NATIVES_DIR = "sc_upscaler_natifs";
   private static final String LIB_NAME = "purescale_dlss.dll";
   private static long successfulFrames;
   private static boolean loadTried = false;
   private static boolean libLoaded = false;
   private static boolean initTried = false;
   private static boolean available = false;
   private static boolean disabled = false;
   private static MethodHandle glIdHandle;
   private static boolean glIdResolved = false;
   private static final String[] GL_ID_NAMES = new String[]{"glId", "getGlId", "getId", "id"};

   private PurescaleDLSS() {
   }

   public static long successfulFrames() {
      return successfulFrames;
   }

   private static synchronized void loadLibrary() {
      if (!loadTried) {
         loadTried = true;

         try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("sc_upscaler_natifs");
            Path lib = dir.resolve("purescale_dlss.dll");
            if (!Files.isRegularFile(lib)) {
               Purescale.LOGGER
                  .info(
                     "[SC Upscaler] DLSS native bridge not installed ({}). Rendu normal.",
                     lib
                  );
               return;
            }

            String prev = System.getProperty("java.library.path", "");
            if (!prev.contains(dir.toString())) {
               System.setProperty("java.library.path", dir + File.pathSeparator + prev);
            }

            String chemin = lib.toAbsolutePath().toString();
            if (PurescaleNativeGuard.blocked(chemin)) {
               throw new IllegalStateException("bloqué : le jeu s'est arrêté brutalement au dernier lancement avec ce fichier");
            }

            System.load(chemin);
            PurescaleNativeGuard.arm(chemin);
            libLoaded = true;
            Purescale.LOGGER.info("[SC Upscaler] DLSS native bridge loaded from {}", lib);
         } catch (Throwable t) {
            Purescale.LOGGER.warn("[SC Upscaler] Failed to load DLSS native bridge; rendu normal", t);
         }
      }
   }



   public static boolean ensureAvailable() {
      // Un seul pont Streamline par lancement : celui de la génération agrandit aussi.
      if (PurescaleOpenGLFG.installed()) {
         return PurescaleOpenGLFG.ensureAvailable();
      }

      if (Accord.vulkan() || !Accord.fichiersSurs(Paquet.DLSS)) {
         return false;
      }

      if (disabled) {
         return false;
      }

      if (!loadTried) {
         loadLibrary();
      }

      if (!libLoaded) {
         return false;
      }

      if (!initTried) {
         initTried = true;

         try {
            int abi;
            try {
               abi = nAbiVersion();
            } catch (UnsatisfiedLinkError e) {
               abi = -1;
            }

            if (abi != 4) {
               disabled = true;
               Purescale.LOGGER
                  .warn(
                     "[SC Upscaler] DLSS native bridge ABI mismatch (dll={}, expected {}). The purescale_dlss.dll in sc_upscaler_natifs/ is out of date - rebuild/replace it. Rendu normal.",
                     abi,
                     4
                  );
               return false;
            }

            Path logDir = FabricLoader.getInstance().getGameDir().resolve("sc_upscaler_natifs");
            available = nInit(logDir.toAbsolutePath().toString());
            Purescale.LOGGER
               .info(
                  "[SC Upscaler] DLSS native device support: {}",
                  available ? "SUPPORTED - awaiting successful evaluation" : "unsupported on this GPU/driver - rendu normal"
               );
            if (available) {
               Purescale.LOGGER
                  .info("[SC Upscaler] Reflex (low latency): {}", nReflexSupported() ? "SUPPORTED" : "unavailable (sl.reflex.dll missing or unsupported)");
            }
         } catch (Throwable t) {
            available = false;
            disabled = true;
            Purescale.LOGGER.warn("[SC Upscaler] DLSS native init threw; disabling DLSS for this session", t);
         }
      }

      return available;
   }

   static boolean pontCharge() {
      return libLoaded;
   }

   public static boolean isAvailable() {
      return PurescaleOpenGLFG.isAvailable() || libLoaded && available && !disabled;
   }

   public static int dlssModeFor(PurescaleConfig.Quality q) {
      return switch (q) {
         case NATIVE_AA -> 6;
         case ULTRA_QUALITY, MAX_QUALITY -> 3;
         case QUALITY -> 3;
         case BALANCED -> 2;
         case PERFORMANCE -> 1;
         case ULTRA_PERFORMANCE -> 4;
         default -> 3;
      };
   }

   public static boolean evaluate(
      GpuTexture color,
      GpuTexture depth,
      GpuTexture motion,
      GpuTexture output,
      int inW,
      int inH,
      int outW,
      int outH,
      int dlssMode,
      int dlssPreset,
      float jitterX,
      float jitterY,
      float sharpness,
      float[] cameraMatrices,
      boolean reset,
      int frameIndex,
      boolean reversedDepth
   ) {
      if (PurescaleOpenGLFG.isAvailable()) {
         PurescaleOpenGLFG.currentColorHintId(0);
         boolean ok = PurescaleOpenGLFG.sr(
            color, depth, motion, output, inW, inH, outW, outH, dlssMode, dlssPreset, jitterX, jitterY, cameraMatrices, reset, frameIndex, reversedDepth
         );
         if (ok) {
            successfulFrames++;
         }

         return ok;
      } else {
         if (!isAvailable()) {
            return false;
         }

         int colorId = glId(color);
         int depthId = glId(depth);
         int motionId = glId(motion);
         int outputId = glId(output);
         if (colorId >= 0 && depthId >= 0 && motionId >= 0 && outputId >= 0) {
            try {
               boolean ok = nEvaluate(
                  colorId,
                  depthId,
                  motionId,
                  outputId,
                  inW,
                  inH,
                  outW,
                  outH,
                  dlssMode,
                  dlssPreset,
                  jitterX,
                  jitterY,
                  sharpness,
                  cameraMatrices,
                  reset,
                  frameIndex,
                  reversedDepth
               );
               if (ok) {
                  successfulFrames++;
               }

               return ok;
            } catch (Throwable t) {
               disabled = true;
               Purescale.LOGGER.error("[SC Upscaler] DLSS evaluate failed; disabling DLSS for this session", t);
               return false;
            }
         } else {
            return false;
         }
      }
   }

   public static void reflexSleep(int mode, int fpsCapUs, int frameIndex) {
      if (!PurescaleOpenGLFG.isAvailable()) {
         if (isAvailable()) {
            try {
               nReflexSleep(mode, fpsCapUs, frameIndex);
            } catch (Throwable t) {
               Purescale.LOGGER.debug("[SC Upscaler] Reflex sleep failed (ignored)", t);
            }
         }
      }
   }

   public static boolean reflexAvailable() {
      if (PurescaleOpenGLFG.isAvailable()) {
         return true;
      }

      if (!isAvailable()) {
         return false;
      }

      try {
         return nReflexSupported();
      } catch (Throwable t) {
         return false;
      }
   }

   public static void shutdown() {
      PurescaleOpenGLFG.shutdown();
      if (libLoaded && initTried) {
         try {
            nShutdown();
         } catch (Throwable t) {
            Purescale.LOGGER.warn("[SC Upscaler] DLSS native shutdown threw", t);
         }

         available = false;
         initTried = false;
      }
   }

   private static synchronized MethodHandle glIdHandle(Class<?> texClass) {
      if (glIdResolved) {
         return glIdHandle;
      }

      glIdResolved = true;
      Lookup lookup = MethodHandles.lookup();

      for (Class<?> c = texClass; c != null && c != Object.class; c = c.getSuperclass()) {
         for (String name : GL_ID_NAMES) {
            try {
               Method m = c.getDeclaredMethod(name);
               if (m.getReturnType() == int.class) {
                  m.setAccessible(true);
                  glIdHandle = lookup.unreflect(m);
                  Purescale.LOGGER.info("[SC Upscaler] DLSS: GL texture id resolved via {}.{}()", c.getName(), name);
                  return glIdHandle;
               }
            } catch (NoSuchMethodException var8) {
            } catch (Throwable t) {
               Purescale.LOGGER.debug("[SC Upscaler] DLSS: {}.{}() not usable", c.getName(), name, t);
            }
         }
      }

      Purescale.LOGGER
         .warn(
            "[SC Upscaler] DLSS: no GL texture id accessor on {} (tried {}). rendu normal - the OpenGL backend is required for DLSS super-resolution.",
            texClass.getName(),
            String.join("/", GL_ID_NAMES)
         );
      return null;
   }

   public static int glId(GpuTexture t) {
      if (t == null) {
         return -1;
      }

      MethodHandle h = glIdHandle(t.getClass());
      if (h == null) {
         return -1;
      }

      try {
         int id = (int)h.invoke((GpuTexture)t);
         return id > 0 ? id : -1;
      } catch (Throwable e) {
         return -1;
      }
   }

   private static native boolean nInit(String var0);

   private static native boolean nEvaluate(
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
      float var12,
      float[] var13,
      boolean var14,
      int var15,
      boolean var16
   );

   private static native void nShutdown();

   private static native int nAbiVersion();

   private static native boolean nReflexSupported();

   private static native void nReflexSleep(int var0, int var1, int var2);
}
