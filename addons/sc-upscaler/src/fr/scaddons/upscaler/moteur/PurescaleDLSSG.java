package fr.scaddons.upscaler.moteur;

import com.mojang.blaze3d.textures.GpuTextureView;
import com.purescale.client.dlss.PurescaleOpenGLFG;

/** Génération d'images DLSS par le pont OpenGL. La voie Vulkan de PureScale n'est pas reprise. */
public final class PurescaleDLSSG {
   private PurescaleDLSSG() {
   }

   public static boolean ensureAvailable() {
      return PurescaleOpenGLFG.ensureAvailable() && PurescaleOpenGLFG.isFGAvailable();
   }

   public static boolean isAvailable() {
      return PurescaleOpenGLFG.isFGAvailable();
   }

   public static int framesToGenerateFor(int factor) {
      return Math.max(1, factor - 1);
   }

   public static boolean setOptions(int mode, int count) {
      return PurescaleOpenGLFG.options(mode, Math.max(1, count));
   }

   public static boolean setConstants(float[] camera, float jx, float jy, float sx, float sy, boolean inverted, boolean reset, int frame) {
      return PurescaleOpenGLFG.constants(camera, jx, jy, inverted, reset, frame);
   }

   public static boolean tagBuffers(
      GpuTextureView depth, GpuTextureView motion, GpuTextureView hudless, GpuTextureView ui, int rw, int rh, int cw, int ch, long commands, int frame
   ) {
      return PurescaleOpenGLFG.tag(
         depth.texture(), motion.texture(), hudless == null ? null : hudless.texture(), ui == null ? null : ui.texture(), rw, rh, cw, ch, frame
      );
   }

   public static void simulationStart(int frame) {
      PurescaleOpenGLFG.marker(0, frame);
   }

   public static void renderSubmitStart(int frame) {
      PurescaleOpenGLFG.marker(1, frame);
      PurescaleOpenGLFG.marker(2, frame);
   }

   public static void renderSubmitEnd(int frame) {
      PurescaleOpenGLFG.marker(3, frame);
   }

   public static void presentMarkerStart(int frame) {
      PurescaleOpenGLFG.marker(4, frame);
   }

   public static void presentMarkerEnd(int frame) {
      PurescaleOpenGLFG.marker(5, frame);
   }

   public static long[] getState() {
      return PurescaleOpenGLFG.state();
   }

   public static void shutdown() {
      PurescaleOpenGLFG.shutdown();
   }
}
