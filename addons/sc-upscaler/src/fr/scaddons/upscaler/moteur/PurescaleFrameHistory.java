package fr.scaddons.upscaler.moteur;

import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class PurescaleFrameHistory {
   private static final float[] SAMPLE_NDC = new float[]{-0.7F, 0.0F, 0.7F};
   private static final float PROBE_NDC_Z = 0.5F;
   private static final Matrix4f curVP = new Matrix4f();
   private static final Matrix4f prevVP = new Matrix4f();
   private static double curX;
   private static double curY;
   private static double curZ;
   private static double prevX;
   private static double prevY;
   private static double prevZ;
   private static boolean hasCurrent = false;
   private static boolean hasPrev = false;
   private static int width;
   private static int height;

   private PurescaleFrameHistory() {
   }

   public static void capture(Matrix4f viewRotProj, double camX, double camY, double camZ, int w, int h) {
      if (hasCurrent) {
         prevVP.set(curVP);
         prevX = curX;
         prevY = curY;
         prevZ = curZ;
         hasPrev = true;
      }

      curVP.set(viewRotProj);
      curX = camX;
      curY = camY;
      curZ = camZ;
      hasCurrent = true;
      width = w;
      height = h;
   }

   public static void reset() {
      hasCurrent = false;
      hasPrev = false;
   }

   public static boolean hasHistory() {
      return hasPrev;
   }

   /** Calculé à la demande : seule la génération d'images s'en sert. */
   public static float lastMotionPixels() {
      return estimateMotionPixels();
   }

   public static Matrix4f currentViewProj() {
      return curVP;
   }

   public static void currentCameraPosition(float[] out, int offset) {
      out[offset] = (float)curX;
      out[offset + 1] = (float)curY;
      out[offset + 2] = (float)curZ;
   }

   public static Matrix4f previousViewProj() {
      return prevVP;
   }

   public static void cameraDelta(float[] out) {
      out[0] = (float)(curX - prevX);
      out[1] = (float)(curY - prevY);
      out[2] = (float)(curZ - prevZ);
   }

   private static float estimateMotionPixels() {
      if (!hasPrev) {
         return 0.0F;
      }

      Matrix4f invCur = new Matrix4f(curVP);
      if (invCur.determinant() == 0.0F) {
         return 0.0F;
      }

      invCur.invert();
      float dx = (float)(curX - prevX);
      float dy = (float)(curY - prevY);
      float dz = (float)(curZ - prevZ);
      float total = 0.0F;
      int count = 0;

      for (float ny : SAMPLE_NDC) {
         for (float nx : SAMPLE_NDC) {
            Vector4f rel = invCur.transform(new Vector4f(nx, ny, 0.5F, 1.0F));
            if (rel.w != 0.0F) {
               float px = rel.x / rel.w;
               float py = rel.y / rel.w;
               float pz = rel.z / rel.w;
               Vector4f clipPrev = prevVP.transform(new Vector4f(px + dx, py + dy, pz + dz, 1.0F));
               if (!(clipPrev.w <= 0.0F)) {
                  float prevNdcX = clipPrev.x / clipPrev.w;
                  float prevNdcY = clipPrev.y / clipPrev.w;
                  float du = (prevNdcX - nx) * 0.5F * width;
                  float dv = (prevNdcY - ny) * 0.5F * height;
                  total += (float)Math.sqrt(du * du + dv * dv);
                  count++;
               }
            }
         }
      }

      return count > 0 ? total / count : 0.0F;
   }
}
