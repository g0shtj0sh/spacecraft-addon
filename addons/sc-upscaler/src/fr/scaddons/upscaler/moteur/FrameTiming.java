package fr.scaddons.upscaler.moteur;

import java.util.Arrays;

public final class FrameTiming {
   private static final long WINDOW_NS = 250000000L;
   private final double[] windows = new double[17];
   private final double[] scratch = new double[this.windows.length];
   private long previous;
   private long elapsed;
   private long sequence;
   private long lastDecision;
   private int frames;
   private int next;
   private int size;
   private int pressure;
   private int headroom;
   private float lastTarget;
   private double recentFps;

   public void reset() {
      this.previous = this.elapsed = this.sequence = this.lastDecision = 0L;
      this.frames = this.next = this.size = this.pressure = this.headroom = 0;
      this.recentFps = 0.0;
      this.lastTarget = 0.0F;
   }

   public void recordWorldRender(long now) {
      long dt = now - this.previous;
      if (this.previous != 0L && dt > 0L && dt <= 2000000000L) {
         this.previous = now;
         this.elapsed += dt;
         this.frames++;
         if (this.elapsed >= 250000000L) {
            this.windows[this.next] = this.frames * 1.0E9 / this.elapsed;
            this.next = (this.next + 1) % this.windows.length;
            this.size = Math.min(this.size + 1, this.windows.length);
            this.sequence++;
            this.elapsed = 0L;
            this.frames = 0;
            if (this.size >= 3) {
               this.recentFps = this.median(3);
            }
         }
      } else {
         this.reset();
         this.previous = now;
      }
   }

   private double median(int count) {
      for (int i = 0; i < count; i++) {
         this.scratch[i] = this.windows[(this.next + this.windows.length - 1 - i) % this.windows.length];
      }

      Arrays.sort(this.scratch, 0, count);
      return (this.scratch[(count - 1) / 2] + this.scratch[count / 2]) * 0.5;
   }

   public double measuredFps() {
      return this.size >= 3 ? this.median(this.size) : 0.0;
   }

   public double recentFps() {
      return this.recentFps;
   }

   public float adjust(float scale, float target) {
      if (target != this.lastTarget || target <= 0.0F) {
         this.lastDecision = this.sequence;
         this.lastTarget = target;
         this.pressure = this.headroom = 0;
         return scale;
      }

      if (this.lastDecision != this.sequence && !(this.recentFps <= 0.0)) {
         this.lastDecision = this.sequence;
         if (this.recentFps < target * 0.92) {
            this.headroom = 0;
            if (++this.pressure >= 3) {
               this.pressure = 0;
               return Math.max(0.4F, scale - (this.recentFps < target * 0.75 ? 0.1F : 0.05F));
            }
         } else if (this.recentFps > target * 1.12) {
            this.pressure = 0;
            if (++this.headroom >= 6) {
               this.headroom = 0;
               return Math.min(1.0F, scale + 0.05F);
            }
         } else {
            this.pressure = this.headroom = 0;
         }

         return scale;
      } else {
         return scale;
      }
   }
}
