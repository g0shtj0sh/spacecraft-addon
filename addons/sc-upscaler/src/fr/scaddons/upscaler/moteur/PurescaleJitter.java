package fr.scaddons.upscaler.moteur;

public final class PurescaleJitter {
   private static final int SEQUENCE = 16;
   private static float jitterX = 0.0F;
   private static float jitterY = 0.0F;
   private static int index = 0;
   private static int lowW = 1;
   private static int lowH = 1;

   private PurescaleJitter() {
   }

   static int phases() {
      return 16;
   }

   private static float halton(int i, int base) {
      float f = 1.0F;
      float r = 0.0F;

      while (i > 0) {
         f /= base;
         r += f * (i % base);
         i /= base;
      }

      return r;
   }

   public static void advance(int lowResW, int lowResH) {
      lowW = Math.max(1, lowResW);
      lowH = Math.max(1, lowResH);
      index = index % 16 + 1;
      jitterX = halton(index, 2) - 0.5F;
      jitterY = halton(index, 3) - 0.5F;
   }

   public static void reset() {
      index = 0;
      jitterX = 0.0F;
      jitterY = 0.0F;
   }

   public static float clipX() {
      return 2.0F * jitterX / lowW;
   }

   public static float clipY() {
      return 2.0F * jitterY / lowH;
   }

   public static float pixelX() {
      return jitterX;
   }

   public static float pixelY() {
      return jitterY;
   }
}
