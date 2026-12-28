package fr.scaddons.upscaler.moteur;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.purescale.client.dlss.PurescaleDLSS;
import com.purescale.client.dlss.PurescaleFSR41;
import com.purescale.client.dlss.PurescaleOpenGLFG;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL32;
import org.lwjgl.system.MemoryStack;

public final class PurescaleRenderer {
   private static final Optional<Vector4fc> NO_CLEAR = Optional.empty();
   private static final int UBO_SIZE = new Std140SizeCalculator().putVec4().putFloat().putVec2().get();
   private static boolean insideLevel = false;
   private static boolean pipelinesReady = false;
   private static CibleScene sceneTarget;
   private static TextureTarget easuTarget;
   private static GpuBuffer easuUbo;
   private static GpuBuffer rcasUbo;
   private static GpuSampler pointSampler;
   private static GpuSampler linearSampler;
   private static TextureTarget fgColorA;
   private static TextureTarget fgColorB;
   private static TextureTarget fgDepthA;
   private static TextureTarget fgDepthB;
   private static boolean fgDepthReady = false;
   private static GpuBuffer interpUbo;
   private static boolean interpReady = false;
   private static boolean interpFlowReady = false;
   private static boolean interpFlowTried = false;
   private static int fgPairCount = 0;
   private static final Matrix4f fgVpA = new Matrix4f();
   private static final Matrix4f fgVpB = new Matrix4f();
   private static double fgPosAX;
   private static double fgPosAY;
   private static double fgPosAZ;
   private static double fgPosBX;
   private static double fgPosBY;
   private static double fgPosBZ;
   private static final Matrix4f fgPendingVp = new Matrix4f();
   private static double fgPendX;
   private static double fgPendY;
   private static double fgPendZ;
   private static boolean fgPendingValid = false;
   private static boolean frameGenBroken = false;
   private static float fgYawA;
   private static float fgPitchA;
   private static float fgYawB;
   private static float fgPitchB;
   private static float fgPendYaw;
   private static float fgPendPitch;
   private static boolean fgCapWarned = false;
   private static final float[] fgLiveAngles = new float[2];
   private static final Quaternionf FG_Q_B = new Quaternionf();
   private static final Quaternionf FG_Q_LIVE = new Quaternionf();
   private static final Quaternionf FG_Q_DELTA = new Quaternionf();
   private static final Matrix4f FG_M_MID = new Matrix4f();
   private static final Matrix4f FG_M_DELTA = new Matrix4f();
   private static final Matrix4f FG_M_INV = new Matrix4f();
   private static long fgRealStartNs = 0L;
   private static float fgRenderMs = 16.0F;
   private static float fgCycleMs = 33.0F;
   private static long fgLastRealPresentNs = 0L;
   private static int consecutiveGenerated = 0;
   private static int lastOutW = 0;
   private static int lastOutH = 0;
   private static int sceneAppliedW = 0;
   private static int sceneAppliedH = 0;
   private static final int INTERP_UBO_SIZE = new Std140SizeCalculator().putMat4f().putMat4f().putMat4f().putVec4().putVec4().putVec4().putVec4().get();
   private static TextureTarget postA;
   private static GpuBuffer compareUbo;
   private static boolean compareReady = false;
   private static boolean compareTried = false;
   private static TextureTarget bfiScratch;
   private static GpuBuffer bfiUbo;
   private static boolean bfiReady = false;
   private static boolean bfiTried = false;
   private static long bfiParity = 0L;
   private static TextureTarget fgCleanScratch;
   private static GpuBuffer fgCleanUbo;
   private static boolean fgCleanReady = false;
   private static boolean fgCleanTried = false;
   private static final int FG_CLEAN_UBO_SIZE = new Std140SizeCalculator().putVec4().putVec4().get();
   private static TextureTarget mvecTarget;
   private static GpuBuffer mvecUbo;
   private static GpuBuffer depthCopyUbo;
   private static boolean mvecReady = false;
   private static boolean mvecTried = false;
   private static boolean depthCopyReady = false;
   private static boolean depthCopyTried = false;
   private static final int MVEC_UBO_SIZE = new Std140SizeCalculator().putMat4f().putMat4f().putVec4().putVec4().get();
   private static long paceLastReleaseNs = 0L;
   private static float paceWorkMs = 16.0F;
   private static final boolean PROFILE = Boolean.getBoolean("purescale.profile");
   private static long profWindowNs = 0L;
   private static int profPresent = 0;
   private static int profReal = 0;
   private static int profGen = 0;
   private static float profFracMin = 1.0F;
   private static float profFracMax = 0.0F;
   private static boolean firstUpscaleLogged = false;
   private static long queueFencePrevious;
   private static long queueFenceLatest;
   private static boolean queueSyncFailed;
   private static final Matrix4f nativeProjection = new Matrix4f();
   private static TextureTarget dlssgHudlessTarget;
   private static TextureTarget dlssgUiTarget;
   private static int dlssgFrameIndex = 0;
   private static boolean dlssgOn = false;
   private static boolean dlssgHistoryValid = false;
   private static boolean dlssgPresentPending = false;
   private static boolean dlssgPrepared = false;
   private static int dlssgMaxGen = 0;
   private static int dlssgLowW;
   private static int dlssgLowH;
   private static int dlssgOutW;
   private static int dlssgOutH;
   private static boolean uiAlphaReady = false;
   private static boolean uiAlphaTried = false;
   private static TextureTarget dlssDepthTarget;
   private static TextureTarget dlssOutTarget;
   private static boolean dlssHistoryValid;
   private static int dlssFrameIndex;
   private static long nativeLastFrameNs;
   private static boolean nativeGeometryReady;
   private static int nativeGeometryW;
   private static int nativeGeometryH;
   private static GpuTexture nativeGeometryDepth;
   private static GpuTexture nativeGeometryMotion;
   private static int dlssFailStreak;
   private static boolean dlssWarned;
   private static boolean dlssEvalOkLast;
   private static boolean dlssEvalReported;
   private static final float[] dlssCameraMatrices = new float[80];
   private static final float[] dlssMat16 = new float[16];
   private static long baseFpsPrevNanos = 0L;
   private static long dlssgMetricWindowNs;
   private static int dlssgRenderedCount;
   private static int dlssgPresentedCount;
   private static float dlssgRenderedFps;
   private static float dlssgPresentedFps;
   private static Boolean dlssgSavedVsync;
   private static boolean fgReverseZ;
   private static boolean adaptiveLive = false;

   private PurescaleRenderer() {
   }

   private static void draw(RenderPass pass) {
      pass.draw(3, 1, 0, 0);
   }

   private static void bindTex(RenderPass pass, String name, GpuTextureView view, boolean linear) {
      pass.bindTexture(name, view, linear ? linearSampler : pointSampler);
   }

   private static boolean samplersReady() {
      return pointSampler != null;
   }

   private static float zZeroToOne(GpuDevice device) {
      return device.getDeviceInfo().isZZeroToOne() ? 1.0F : 0.0F;
   }

   private static TextureTarget makeTarget(String name, int w, int h, boolean depth, PurescaleRenderer.Fmt fmt) {
      GpuFormat g = switch (fmt) {
         case RGBA8 -> GpuFormat.RGBA8_UNORM;
         case RG16F -> GpuFormat.RG16_FLOAT;
         case R32F -> GpuFormat.R32_FLOAT;
      };
      return new TextureTarget(name, w, h, depth, g);
   }

   private static void profPresentTick() {
      long now = System.nanoTime();
      if (profWindowNs == 0L) {
         profWindowNs = now;
      }

      profPresent++;
      long elapsed = now - profWindowNs;
      if (elapsed >= 2000000000L) {
         double sec = elapsed / 1.0E9;
         Purescale.LOGGER
            .info(
               "[Purescale/PROF] present={} fps | real={} fps | gen={}% | renderMs={} | cycleMs={} | frac=[{}..{}]",
               Math.round(profPresent / sec),
               Math.round(profReal / sec),
               Math.round(100.0 * profGen / Math.max(1, profPresent)),
               String.format("%.1f", fgRenderMs),
               String.format("%.1f", fgCycleMs),
               String.format("%.2f", profFracMin),
               String.format("%.2f", profFracMax)
            );
         profPresent = 0;
         profReal = 0;
         profGen = 0;
         profFracMin = 1.0F;
         profFracMax = 0.0F;
         profWindowNs = now;
      }
   }

   public static boolean isInsideLevel() {
      return insideLevel;
   }

   public static RenderTarget sceneTarget() {
      return sceneTarget;
   }

   public static int internalWidth() {
      return sceneTarget != null ? sceneTarget.width : -1;
   }

   public static int internalHeight() {
      return sceneTarget != null ? sceneTarget.height : -1;
   }

   public static int outputWidth() {
      return lastOutW;
   }

   public static int outputHeight() {
      return lastOutH;
   }

   private static void logFirstUpscale(RenderTarget mainTarget) {
      if (!firstUpscaleLogged) {
         firstUpscaleLogged = true;
         PurescaleConfig cfg = PurescaleConfig.get();
         boolean shaderPack = FabricLoader.getInstance().isModLoaded("iris");
         Purescale.LOGGER
            .info(
               "[SC Upscaler] Upscaling engaged: {}x{} -> {}x{} (mode={}, quality={}, frameGen={}x, shaderMod={})",
               sceneTarget != null ? sceneTarget.width : -1,
               sceneTarget != null ? sceneTarget.height : -1,
               mainTarget.width,
               mainTarget.height,
               cfg.mode,
               cfg.quality,
               cfg.frameGenFactor(),
               shaderPack ? "iris present" : "none"
            );
      }
   }

   public static float realCycleMs() {
      if (PurescaleConfig.get().fgEngine == PurescaleConfig.FgEngine.DLSS_FG) {
         float fps = dlssgRenderedFps > 0.0F ? dlssgRenderedFps : Minecraft.getInstance().getFps();
         return fps > 0.0F ? 1000.0F / fps : 0.0F;
      } else {
         return fgCycleMs;
      }
   }

   public static void markOutsideLevel() {
      insideLevel = false;
      PurescaleTerrainLod.end();
   }

   /** Le monde de cette image se dessine dans l'image du jeu. */
   public static void sansNous() {
      Bascule.image(0);
   }

   public static boolean shouldEngage() {
      return PurescaleConfig.get().isActive() || PurescaleConfig.get().isFrameGenActive();
   }

   public static void beginLevel(RenderTarget mainTarget) {
      PurescaleConfig cfg = PurescaleConfig.get();
      cfg.autoFgEngaged = false;
      cfg.motionScale = 1.0F;
      int outW = mainTarget.width;
      int outH = mainTarget.height;
      lastOutW = outW;
      lastOutH = outH;
      int lowW = outW;
      int lowH = outH;
      if (cfg.isActive()) {
         float scale = cfg.effectiveRenderScale();
         lowW = Math.max(1, Math.round(outW * scale));
         lowH = Math.max(1, Math.round(outH * scale));
      }

      if (!cfg.isVendorUpscaler() && lowW < outW && sceneAppliedW > 0 && sceneAppliedW <= outW) {
         int tolW = Math.max(12, sceneAppliedW / 12);
         int tolH = Math.max(12, sceneAppliedH / 12);
         if (Math.abs(lowW - sceneAppliedW) <= tolW && Math.abs(lowH - sceneAppliedH) <= tolH) {
            lowW = sceneAppliedW;
            lowH = sceneAppliedH;
         }
      }

      sceneAppliedW = lowW;
      sceneAppliedH = lowH;
      ensureResources(lowW, lowH);
      if (!pipelinesReady) {
         return;   // carte qui refuse FSR 1 : le monde reste dessiné normalement
      }

      if (cfg.isActive() && cfg.mode == PurescaleConfig.UpscaleMode.XAIS2_ULTRA) {
         PasseMemoire.prete(RenderSystem.getDevice());
      }

      if (jitterActive()) {
         PurescaleTerrainLod.begin(lowW, outW, cfg.lodBiasExtra, cfg.softTextures);
      }

      if (jitterActive()) {
         PurescaleJitter.advance(lowW, lowH);
      } else {
         PurescaleJitter.reset();
      }

      insideLevel = true;
      Bascule.image(sceneTarget.version());
   }

   public static boolean jitterActive() {
      PurescaleConfig cfg = PurescaleConfig.get();
      return cfg.isActive() && (cfg.isVendorUpscaler() || cfg.isTemporalMode() && PasseMemoire.prete());
   }

   public static float realFpsForAuto() {
      return PurescaleConfig.get().targetFps.value;
   }

   public static void updateAutoFps(PurescaleConfig cfg) {
      cfg.autoFgEngaged = false;
   }

   /** L'image du monde est finie : elle est agrandie vers celle du jeu. */
   public static void upscaleTo(RenderTarget mainTarget) {
      PurescaleTerrainLod.end();
      if (sceneTarget == null) {
         return;
      }

      GpuDevice device = RenderSystem.getDevice();
      CommandEncoder enc = device.createCommandEncoder();
      PurescaleConfig cfg = PurescaleConfig.get();
      int lowW = sceneTarget.width;
      int lowH = sceneTarget.height;
      int outW = mainTarget.width;
      int outH = mainTarget.height;
      if (!cfg.isActive()) {
         enc.copyTextureToTexture(sceneTarget.getColorTexture(), mainTarget.getColorTexture(), 0, 0, 0, 0, 0, Math.min(lowW, outW), Math.min(lowH, outH));
         return;
      }

      if (!pipelinesReady) {
         return;
      }

      logFirstUpscale(mainTarget);
      boolean comparer = cfg.compareView;
      if (comparer) {
         ensureCompare(device);
         comparer = compareReady;
      }

      if (comparer) {
         ensurePostTargets(device, outW, outH);
      } else if (postA != null) {
         postA.destroyBuffers();
         postA = null;
      }

      RenderTarget sortie = comparer ? postA : mainTarget;
      if (!vendeur(device, enc, cfg, sortie, lowW, lowH, outW, outH)) {
         integreOuFsr1(device, enc, cfg, sortie, lowW, lowH, outW, outH);
      }

      if (comparer) {
         comparePass(enc, sortie, mainTarget, outW, outH);
      }
   }

   /** Le monde et la main sont finis : la génération d'images, s'il y en a, part de cette image. */
   public static void terminer(RenderTarget mainTarget) {
      GpuDevice device = RenderSystem.getDevice();
      frameGenCompleteReal(device, device.createCommandEncoder(), mainTarget);
   }

   private static boolean vendeur(GpuDevice device, CommandEncoder enc, PurescaleConfig cfg, RenderTarget sortie, int lowW, int lowH, int outW, int outH) {
      if (!cfg.isVendorUpscaler()) {
         return false;
      }

      if ((cfg.mode == PurescaleConfig.UpscaleMode.DLSS ? PurescaleDLSS.ensureAvailable() : PurescaleFSR41.ensureAvailable())
         && runDlss(device, enc, sortie, lowW, lowH, outW, outH)) {
         PasseMemoire.fermer();
         if (easuTarget != null) {
            easuTarget.destroyBuffers();
            easuTarget = null;
         }

         return true;
      }

      dlssHistoryValid = false;
      dlssReport(false, "native runtime unavailable: " + (cfg.mode == PurescaleConfig.UpscaleMode.FSR41 ? PurescaleFSR41.status() : "DLSS"));
      return false;
   }

   /** Intégré : mouvement s'il y en a, mémoire, netteté. FSR 1 : agrandissement, netteté. */
   private static void integreOuFsr1(GpuDevice device, CommandEncoder enc, PurescaleConfig cfg, RenderTarget sortie, int lowW, int lowH, int outW, int outH) {
      if (!cfg.isVendorUpscaler() && !cfg.wantsDlssgFrameGen()) {
         libererVendeur();
      }

      GpuTextureView image = null;
      if (cfg.isTemporalMode() && PasseMemoire.prete(device) && sceneTarget.getDepthTextureView() != null) {
         image = PasseMemoire.dessiner(device, enc, sceneTarget, outW, outH, pointSampler, linearSampler, zZeroToOne(device) > 0.5F);
      }

      if (image != null) {
         if (easuTarget != null) {
            easuTarget.destroyBuffers();
            easuTarget = null;
         }
      } else {
         if (easuTarget == null) {
            easuTarget = makeTarget("purescale_easu", outW, outH, false, PurescaleRenderer.Fmt.RGBA8);
         } else if (easuTarget.width != outW || easuTarget.height != outH) {
            easuTarget.resize(outW, outH);
         }

         boolean decalee = jitterActive();
         try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, UBO_SIZE)
               .putVec4(lowW, lowH, outW, outH)
               .putFloat(0.0F)
               .putVec2(decalee ? PurescaleJitter.pixelX() : 0.0F, decalee ? PurescaleJitter.pixelY() : 0.0F)
               .get();
            enc.writeToBuffer(easuUbo.slice(), data);
         }

         try (RenderPass pass = enc.createRenderPass(() -> "purescale/easu", easuTarget.getColorTextureView(), NO_CLEAR)) {
            pass.setPipeline(PurescaleShaders.EASU);
            bindTex(pass, "InSampler", sceneTarget.getColorTextureView(), false);
            pass.setUniform("FsrConfig", easuUbo);
            draw(pass);
         }

         image = easuTarget.getColorTextureView();
         if (!cfg.isTemporalMode()) {
            PasseMemoire.fermer();
            if (!cfg.wantsDlssgFrameGen()) {
               PasseMouvement.fermer();
            }
         }
      }

      try (MemoryStack stack = MemoryStack.stackPush()) {
         ByteBuffer data = Std140Builder.onStack(stack, UBO_SIZE).putVec4(outW, outH, outW, outH).putFloat(cfg.sharpness).putVec2(0.0F, 0.0F).get();
         enc.writeToBuffer(rcasUbo.slice(), data);
      }

      try (RenderPass pass = enc.createRenderPass(() -> "purescale/rcas", sortie.getColorTextureView(), NO_CLEAR)) {
         pass.setPipeline(PurescaleShaders.RCAS);
         bindTex(pass, "InSampler", image, false);
         pass.setUniform("FsrConfig", rcasUbo);
         draw(pass);
      }
   }

   /** Textures de DLSS et FSR 4.1 : jusqu'à une image entière gardée pour rien après un changement de méthode. */
   private static void libererVendeur() {
      if (dlssDepthTarget != null) {
         dlssDepthTarget.destroyBuffers();
         dlssDepthTarget = null;
      }

      if (dlssOutTarget != null) {
         dlssOutTarget.destroyBuffers();
         dlssOutTarget = null;
      }

      if (mvecTarget != null) {
         mvecTarget.destroyBuffers();
         mvecTarget = null;
      }

      nativeGeometryReady = false;
      nativeGeometryDepth = nativeGeometryMotion = null;
      dlssHistoryValid = false;
   }

   public static void limitGpuQueue(Minecraft client) {
      PurescaleConfig cfg = PurescaleConfig.get();
      if (!queueSyncFailed
         && cfg.gpuQueueLimit
         && !frameGenBroken
         && cfg.isFrameGenActive()
         && cfg.fgEngine != PurescaleConfig.FgEngine.DLSS_FG
         && !cfg.isVendorUpscaler()
         && client.level != null
         && !client.isPaused()
         && client.gui.screen() == null
         && !Accord.vulkan()) {
         try {
            if (!GL.getCapabilities().OpenGL32) {
               return;
            }

            if (queueFencePrevious != 0L) {
               int result = GL32.glClientWaitSync(queueFencePrevious, 1, 50000000L);
               if (result == 37149) {
                  throw new IllegalStateException("OpenGL frame queue fence wait failed");
               }

               GL32.glDeleteSync(queueFencePrevious);
            }

            queueFencePrevious = queueFenceLatest;
            queueFenceLatest = GL32.glFenceSync(37143, 0);
            if (queueFenceLatest == 0L) {
               throw new IllegalStateException("OpenGL could not create a frame queue fence");
            }
         } catch (RuntimeException e) {
            queueSyncFailed = true;
            releaseGpuQueue();
            Purescale.LOGGER.warn("[SC Upscaler] GPU queue limiting unavailable for this session", e);
         }
      } else {
         releaseGpuQueue();
      }
   }

   public static void releaseGpuQueue() {
      if (queueFencePrevious != 0L || queueFenceLatest != 0L) {
         try {
            if (queueFencePrevious != 0L) {
               GL32.glDeleteSync(queueFencePrevious);
            }

            if (queueFenceLatest != 0L) {
               GL32.glDeleteSync(queueFenceLatest);
            }
         } catch (IllegalStateException var4) {
         } finally {
            queueFenceLatest = 0L;
            queueFencePrevious = 0L;
         }
      }
   }

   public static void framePaceTick() {
      PurescaleConfig cfg = PurescaleConfig.get();
      if (cfg.framePacing && !cfg.isFrameGenActive()) {
         long now = System.nanoTime();
         if (paceLastReleaseNs > 0L) {
            float workMs = (float)(now - paceLastReleaseNs) / 1000000.0F;
            if (workMs > 0.0F && workMs < 1000.0F) {
               paceWorkMs = paceWorkMs * 0.9F + workMs * 0.1F;
            }

            long targetNs = paceLastReleaseNs + (long)(paceWorkMs * 1000000.0F);
            if (now < targetNs) {
               sleepNanos(targetNs - now);
               now = System.nanoTime();
            }
         }

         paceLastReleaseNs = now;
      } else {
         paceLastReleaseNs = 0L;
      }
   }

   private static void applyBfiIfDark(GpuDevice device, CommandEncoder enc, RenderTarget mainTarget) {
      PurescaleConfig cfg = PurescaleConfig.get();
      if (cfg.bfi && !cfg.peekNative && !cfg.compareView && !cfg.benchmarkActive) {
         long parity = bfiParity++;
         if ((parity & 1L) != 0L) {
            if (!(Minecraft.getInstance().getFps() < 90.0F)) {
               float strength = Math.max(0.0F, Math.min(1.0F, cfg.bfiStrength));
               if (!(strength <= 0.001F)) {
                  try {
                     ensureBfi(device, mainTarget.width, mainTarget.height);
                     if (!bfiReady || bfiScratch == null || bfiUbo == null || !samplersReady()) {
                        return;
                     }

                     int w = Math.min(mainTarget.width, bfiScratch.width);
                     int h = Math.min(mainTarget.height, bfiScratch.height);
                     enc.copyTextureToTexture(mainTarget.getColorTexture(), bfiScratch.getColorTexture(), 0, 0, 0, 0, 0, w, h);
                     float dim = 1.0F - strength;

                     try (MemoryStack stack = MemoryStack.stackPush()) {
                        ByteBuffer data = Std140Builder.onStack(stack, UBO_SIZE)
                           .putVec4(mainTarget.width, mainTarget.height, mainTarget.width, mainTarget.height)
                           .putFloat(dim)
                           .get();
                        enc.writeToBuffer(bfiUbo.slice(), data);
                     }

                     try (RenderPass pass = enc.createRenderPass(() -> "purescale/bfi", mainTarget.getColorTextureView(), NO_CLEAR)) {
                        pass.setPipeline(PurescaleShaders.BFI);
                        bindTex(pass, "InSampler", bfiScratch.getColorTextureView(), false);
                        pass.setUniform("FsrConfig", bfiUbo);
                        draw(pass);
                     }
                  } catch (Throwable t) {
                     cfg.bfi = false;
                     Purescale.LOGGER.error("[SC Upscaler] BFI strobe pass failed; disabling it", t);
                  }
               }
            }
         }
      }
   }

   private static void ensureBfi(GpuDevice device, int w, int h) {
      if (!bfiTried) {
         bfiReady = device.precompilePipeline(PurescaleShaders.BFI).isValid();
         bfiTried = true;
         if (!bfiReady) {
            Purescale.LOGGER.warn("[SC Upscaler] BFI pipeline compile failed; strobe disabled");
         }
      }

      if (bfiReady) {
         if (bfiUbo == null) {
            bfiUbo = device.createBuffer(() -> "purescale/bfi_ubo", 136, UBO_SIZE);
         }

         if (bfiScratch == null) {
            bfiScratch = makeTarget("purescale_bfi_scratch", w, h, false, PurescaleRenderer.Fmt.RGBA8);
         } else if (bfiScratch.width != w || bfiScratch.height != h) {
            bfiScratch.resize(w, h);
         }
      }
   }

   private static void applyFgClean(GpuDevice device, CommandEncoder enc, RenderTarget out) {
      PurescaleConfig cfg = PurescaleConfig.get();
      float dn = cfg.fgDenoise ? Math.max(0.0F, Math.min(1.0F, cfg.fgDenoiseStrength)) : 0.0F;
      float sh = cfg.fgClarity ? Math.max(0.0F, Math.min(1.0F, cfg.fgClarityStrength)) : 0.0F;
      if (!(dn <= 0.001F) || !(sh <= 0.001F)) {
         try {
            ensureFgClean(device, out.width, out.height);
            if (!fgCleanReady || fgCleanScratch == null || fgCleanUbo == null || !samplersReady()) {
               return;
            }

            int w = Math.min(out.width, fgCleanScratch.width);
            int h = Math.min(out.height, fgCleanScratch.height);
            enc.copyTextureToTexture(out.getColorTexture(), fgCleanScratch.getColorTexture(), 0, 0, 0, 0, 0, w, h);

            try (MemoryStack stack = MemoryStack.stackPush()) {
               ByteBuffer data = Std140Builder.onStack(stack, FG_CLEAN_UBO_SIZE)
                  .putVec4(out.width, out.height, out.width, out.height)
                  .putVec4(dn, sh, 0.0F, 0.0F)
                  .get();
               enc.writeToBuffer(fgCleanUbo.slice(), data);
            }

            try (RenderPass pass = enc.createRenderPass(() -> "purescale/fg_clean", out.getColorTextureView(), NO_CLEAR)) {
               pass.setPipeline(PurescaleShaders.FG_CLEAN);
               bindTex(pass, "InSampler", fgCleanScratch.getColorTextureView(), false);
               pass.setUniform("FsrConfig", fgCleanUbo);
               draw(pass);
            }
         } catch (Throwable t) {
            cfg.fgDenoise = false;
            cfg.fgClarity = false;
            Purescale.LOGGER.error("[SC Upscaler] FG clean pass failed; disabling it", t);
         }
      }
   }

   private static void ensureFgClean(GpuDevice device, int w, int h) {
      if (!fgCleanTried) {
         fgCleanReady = device.precompilePipeline(PurescaleShaders.FG_CLEAN).isValid();
         fgCleanTried = true;
         if (!fgCleanReady) {
            Purescale.LOGGER.warn("[SC Upscaler] FG clean pipeline compile failed; denoiser/clarity disabled");
         }
      }

      if (fgCleanReady) {
         if (fgCleanUbo == null) {
            fgCleanUbo = device.createBuffer(() -> "purescale/fg_clean_ubo", 136, FG_CLEAN_UBO_SIZE);
         }

         if (fgCleanScratch == null) {
            fgCleanScratch = makeTarget("purescale_fg_clean_scratch", w, h, false, PurescaleRenderer.Fmt.RGBA8);
         } else if (fgCleanScratch.width != w || fgCleanScratch.height != h) {
            fgCleanScratch.resize(w, h);
         }
      }
   }

   private static void ensurePostTargets(GpuDevice device, int w, int h) {
      if (postA == null) {
         postA = makeTarget("purescale_post_a", w, h, false, PurescaleRenderer.Fmt.RGBA8);
      } else if (postA.width != w || postA.height != h) {
         postA.resize(w, h);
      }

   }

   private static void ensureCompare(GpuDevice device) {
      if (!compareTried) {
         compareReady = device.precompilePipeline(PurescaleShaders.COMPARE).isValid();
         compareTried = true;
         if (!compareReady) {
            Purescale.LOGGER.warn("[SC Upscaler] Compare pipeline compile failed; A/B view disabled");
         }
      }

      if (compareReady && compareUbo == null) {
         compareUbo = device.createBuffer(() -> "purescale/compare_ubo", 136, UBO_SIZE);
      }
   }

   private static void comparePass(CommandEncoder enc, RenderTarget pipelineSrc, RenderTarget dst, int outW, int outH) {
      try (MemoryStack stack = MemoryStack.stackPush()) {
         ByteBuffer data = Std140Builder.onStack(stack, UBO_SIZE).putVec4(outW, outH, outW, outH).putFloat(0.5F)
            .putVec2(jitterActive() ? PurescaleJitter.pixelX() / sceneTarget.width : 0.0F, jitterActive() ? PurescaleJitter.pixelY() / sceneTarget.height : 0.0F).get();
         enc.writeToBuffer(compareUbo.slice(), data);
      }

      try (RenderPass pass = enc.createRenderPass(() -> "purescale/compare", dst.getColorTextureView(), NO_CLEAR)) {
         pass.setPipeline(PurescaleShaders.COMPARE);
         bindTex(pass, "Pipeline", pipelineSrc.getColorTextureView(), false);
         bindTex(pass, "Source", sceneTarget.getColorTextureView(), true);
         pass.setUniform("CmpConfig", compareUbo);
         draw(pass);
      }
   }

   public static Matrix4f nativeProjection() {
      return nativeProjection;
   }

   public static void setNativeProjection(Matrix4f projection) {
      nativeProjection.set(projection);
   }

   private static boolean prepareNativeGeometry(GpuDevice device, CommandEncoder enc, int w, int h) {
      if (sceneTarget != null && mvecTarget != null) {
         GpuTexture depth = sceneTarget.getDepthTexture();
         GpuTexture motion = mvecTarget.getColorTexture();
         if (nativeGeometryReady && nativeGeometryW == w && nativeGeometryH == h && nativeGeometryDepth == depth && nativeGeometryMotion == motion) {
            return true;
         }

         if (!mvecPass(device, enc, w, h)) {
            return false;
         }

         if (!dlssDepthCopyPass(enc, w, h)) {
            return false;
         }

         nativeGeometryReady = true;
         nativeGeometryW = w;
         nativeGeometryH = h;
         nativeGeometryDepth = depth;
         nativeGeometryMotion = motion;
         return true;
      } else {
         return false;
      }
   }

   private static final Matrix4f MVEC_DECALAGE = new Matrix4f(), MVEC_INVERSE = new Matrix4f(), MVEC_AVANT = new Matrix4f();
   private static final float[] MVEC_DELTA = new float[3];

   private static boolean mvecPass(GpuDevice device, CommandEncoder enc, int lowW, int lowH) {
      if (mvecReady
         && mvecTarget != null
         && samplersReady()
         && sceneTarget != null
         && sceneTarget.getDepthTextureView() != null
         && PurescaleFrameHistory.hasHistory()) {
         boolean decalee = jitterActive();
         MVEC_DECALAGE.translation(decalee ? PurescaleJitter.clipX() : 0.0F, decalee ? PurescaleJitter.clipY() : 0.0F, 0.0F);
         Matrix4f invCur = MVEC_DECALAGE.mul(PurescaleFrameHistory.currentViewProj(), MVEC_INVERSE).invert();
         if (!invCur.isFinite()) {
            return false;
         }

         Matrix4f prevVp = MVEC_DECALAGE.mul(PurescaleFrameHistory.previousViewProj(), MVEC_AVANT);
         float[] delta = MVEC_DELTA;
         PurescaleFrameHistory.cameraDelta(delta);
         float zZeroToOne = zZeroToOne(device);
         if (!PasseMouvement.dessiner(device, enc, sceneTarget, pointSampler, invCur, prevVp, zZeroToOne > 0.5F)) {
            return false;
         }

         try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, MVEC_UBO_SIZE)
               .putMat4f(invCur)
               .putMat4f(prevVp)
               .putVec4(delta[0], delta[1], delta[2], 0.0F)
               .putVec4(zZeroToOne, PasseMouvement.endroit() ? 1.0F : 0.0F, PasseMouvement.seuilMain(), 0.0F)
               .get();
            enc.writeToBuffer(mvecUbo.slice(), data);
         }

         try (RenderPass pass = enc.createRenderPass(() -> "purescale/mvec", mvecTarget.getColorTextureView(), NO_CLEAR)) {
            pass.setPipeline(PurescaleShaders.MVEC);
            bindTex(pass, "InDepth", sceneTarget.getDepthTextureView(), false);
            bindTex(pass, "ObjMotion", PasseMouvement.vue(), false);
            pass.setUniform("MvecConfig", mvecUbo);
            draw(pass);
         }

         return true;
      } else {
         return false;
      }
   }

   private static boolean dlssDepthCopyPass(CommandEncoder enc, int lowW, int lowH) {
      if (depthCopyReady
         && dlssDepthTarget != null
         && depthCopyUbo != null
         && samplersReady()
         && sceneTarget != null
         && sceneTarget.getDepthTextureView() != null) {
         try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, UBO_SIZE).putVec4(lowW, lowH, lowW, lowH).putFloat(0.0F).get();
            enc.writeToBuffer(depthCopyUbo.slice(), data);
         }

         try (RenderPass pass = enc.createRenderPass(() -> "purescale/depth_copy", dlssDepthTarget.getColorTextureView(), NO_CLEAR)) {
            pass.setPipeline(PurescaleShaders.DEPTH_COPY);
            bindTex(pass, "InSampler", sceneTarget.getDepthTextureView(), false);
            pass.setUniform("FsrConfig", depthCopyUbo);
            draw(pass);
         }

         return true;
      } else {
         return false;
      }
   }

   private static void ensureDlssTargets(GpuDevice device, int lowW, int lowH, int outW, int outH) {
      if (!mvecTried) {
         mvecReady = device.precompilePipeline(PurescaleShaders.MVEC).isValid();
         mvecTried = true;
         if (!mvecReady) {
            Purescale.LOGGER.warn("[SC Upscaler] MVEC pipeline compile failed; DLSS motion vectors unavailable");
         }
      }

      if (!depthCopyTried) {
         depthCopyReady = device.precompilePipeline(PurescaleShaders.DEPTH_COPY).isValid();
         depthCopyTried = true;
         if (!depthCopyReady) {
            Purescale.LOGGER.warn("[SC Upscaler] Depth-copy pipeline compile failed; DLSS depth unavailable");
         }
      }

      if (mvecReady && depthCopyReady) {
         if (mvecUbo == null) {
            mvecUbo = device.createBuffer(() -> "purescale/mvec_ubo", 136, MVEC_UBO_SIZE);
         }

         if (depthCopyUbo == null) {
            depthCopyUbo = device.createBuffer(() -> "purescale/depth_copy_ubo", 136, UBO_SIZE);
         }

         if (mvecTarget == null) {
            mvecTarget = makeTarget("purescale_mvec", lowW, lowH, false, PurescaleRenderer.Fmt.RG16F);
            dlssHistoryValid = false;
         } else if (mvecTarget.width != lowW || mvecTarget.height != lowH) {
            mvecTarget.resize(lowW, lowH);
         }

         if (dlssDepthTarget == null) {
            dlssDepthTarget = makeTarget("purescale_dlss_depth", lowW, lowH, false, PurescaleRenderer.Fmt.R32F);
            dlssHistoryValid = false;
         } else if (dlssDepthTarget.width != lowW || dlssDepthTarget.height != lowH) {
            dlssDepthTarget.resize(lowW, lowH);
         }

         if (dlssOutTarget == null) {
            dlssOutTarget = makeTarget("purescale_dlss_out", outW, outH, false, PurescaleRenderer.Fmt.RGBA8);
            dlssHistoryValid = false;
         } else if (dlssOutTarget.width != outW || dlssOutTarget.height != outH) {
            dlssOutTarget.resize(outW, outH);
            dlssHistoryValid = false;
         }
      }
   }

   private static boolean runDlss(GpuDevice device, CommandEncoder enc, RenderTarget stageOut, int lowW, int lowH, int outW, int outH) {
      if (sceneTarget != null && sceneTarget.getDepthTexture() != null) {
         ensureDlssTargets(device, lowW, lowH, outW, outH);
         if (!mvecReady || !depthCopyReady || mvecTarget == null || dlssDepthTarget == null || dlssOutTarget == null) {
            return dlssReport(false, "mvec/depth pipeline or target not ready");
         }

         if (!prepareNativeGeometry(device, enc, lowW, lowH)) {
            dlssHistoryValid = false;
            return dlssReport(false, "depth/motion preparation (no frame history yet?)");
         }

         packDlssCameraMatrices(dlssCameraMatrices);
         PurescaleConfig cfg = PurescaleConfig.get();
         int dlssMode = PurescaleDLSS.dlssModeFor(cfg.quality);
         boolean reset = !dlssHistoryValid;
         boolean ok;
         if (cfg.mode == PurescaleConfig.UpscaleMode.FSR41) {
            boolean reversed = nativeProjection.m22() >= 0.0F;
            float near = Math.abs(nativeProjection.m32() / (nativeProjection.m22() + (reversed ? 1.0F : 0.0F)));
            float far = Math.abs(nativeProjection.m32() / (nativeProjection.m22() + (reversed ? 0.0F : 1.0F)));
            float fov = 2.0F * (float)Math.atan(1.0F / nativeProjection.m11());
            long now = System.nanoTime();
            float dt = nativeLastFrameNs == 0L ? 16.667F : Math.min(100.0F, (float)(now - nativeLastFrameNs) / 1000000.0F);
            nativeLastFrameNs = now;
            ok = PurescaleFSR41.evaluate(
               sceneTarget.getColorTexture(),
               dlssDepthTarget.getColorTexture(),
               mvecTarget.getColorTexture(),
               dlssOutTarget.getColorTexture(),
               lowW,
               lowH,
               outW,
               outH,
               PurescaleJitter.pixelX(),
               PurescaleJitter.pixelY(),
               cfg.sharpness,
               dt,
               near,
               far,
               fov,
               reset,
               reversed
            );
         } else {
            ok = PurescaleDLSS.evaluate(
               sceneTarget.getColorTexture(),
               dlssDepthTarget.getColorTexture(),
               mvecTarget.getColorTexture(),
               dlssOutTarget.getColorTexture(),
               lowW,
               lowH,
               outW,
               outH,
               dlssMode,
               0,
               PurescaleJitter.pixelX(),
               PurescaleJitter.pixelY(),
               cfg.sharpness,
               dlssCameraMatrices,
               reset,
               dlssFrameIndex++,
               nativeProjection.m22() >= 0.0F
            );
         }

         if (!ok) {
            dlssHistoryValid = false;
            return dlssReport(false, "NGX evaluate rejected the frame (see sl.log)");
         } else {
            dlssHistoryValid = true;
            int w = Math.min(dlssOutTarget.width, stageOut.width);
            int h = Math.min(dlssOutTarget.height, stageOut.height);
            enc.copyTextureToTexture(dlssOutTarget.getColorTexture(), stageOut.getColorTexture(), 0, 0, 0, 0, 0, w, h);
            dlssReport(true, null);
            return true;
         }
      } else {
         return dlssReport(false, "scene has no depth buffer");
      }
   }

   private static boolean dlssReport(boolean ok, String reason) {
      if (!ok) {
         dlssEvalOkLast = false;
         dlssEvalReported = true;
         dlssFailStreak++;
         if (dlssFailStreak >= 45) {
            Accord.panne(reason);
         }

         if (dlssFailStreak >= 45 && !dlssWarned) {
            dlssWarned = true;
            Purescale.LOGGER
               .warn(
                  "[SC Upscaler] DLSS/FSR a échoué {} images de suite (étape : {}) : retour au rendu normal.",
                  dlssFailStreak,
                  reason == null ? "?" : reason
               );
         }

         return false;
      } else {
         dlssFailStreak = 0;
         if (!dlssEvalOkLast || !dlssEvalReported) {
            dlssEvalReported = true;
            dlssEvalOkLast = true;
            Purescale.LOGGER
               .info(
                  dlssWarned
                     ? "[SC Upscaler] DLSS super-resolution recovered - GPU tensor path is producing frames again."
                     : "[SC Upscaler] DLSS super-resolution active - GPU tensor path is producing frames."
               );
            dlssWarned = false;
         }

         return true;
      }
   }

   private static void packDlssCameraMatrices(float[] out) {
      Arrays.fill(out, 0.0F);
      if (PurescaleFrameHistory.hasHistory()) {
         Matrix4f curVp = new Matrix4f(PurescaleFrameHistory.currentViewProj());
         if (curVp.determinant() != 0.0F) {
            Matrix4f invCur = new Matrix4f(curVp).invert();
            Matrix4f prevVp = new Matrix4f(PurescaleFrameHistory.previousViewProj());
            float[] delta = new float[3];
            PurescaleFrameHistory.cameraDelta(delta);
            Matrix4f clipToPrevClip = new Matrix4f(prevVp).mul(new Matrix4f().translation(delta[0], delta[1], delta[2])).mul(invCur);
            Matrix4f prevClipToClip = new Matrix4f(clipToPrevClip);
            if (prevClipToClip.determinant() != 0.0F) {
               prevClipToClip.invert();
            } else {
               prevClipToClip.identity();
            }

            putMat(out, 0, clipToPrevClip);
            putMat(out, 16, prevClipToClip);
            putMat(out, 32, nativeProjection);
            putMat(out, 48, new Matrix4f(nativeProjection).invert());
            PurescaleFrameHistory.currentCameraPosition(out, 64);
            Matrix4f inverseView = new Matrix4f(invCur).mul(nativeProjection);
            out[67] = inverseView.m00();
            out[68] = inverseView.m01();
            out[69] = inverseView.m02();
            out[70] = inverseView.m10();
            out[71] = inverseView.m11();
            out[72] = inverseView.m12();
            out[73] = -inverseView.m20();
            out[74] = -inverseView.m21();
            out[75] = -inverseView.m22();
            boolean reversed = nativeProjection.m22() >= 0.0F;
            out[76] = Math.abs(nativeProjection.m32() / (nativeProjection.m22() + (reversed ? 1.0F : 0.0F)));
            float far = Math.abs(nativeProjection.m32() / (nativeProjection.m22() + (reversed ? 0.0F : 1.0F)));
            out[77] = Float.isFinite(far) ? far : 1000000.0F;
            out[78] = 2.0F * (float)Math.atan(1.0F / Math.abs(nativeProjection.m11()));
            out[79] = Math.abs(nativeProjection.m11() / nativeProjection.m00());
         }
      }
   }

   private static void putMat(float[] out, int offset, Matrix4f m) {
      m.get(dlssMat16);
      System.arraycopy(dlssMat16, 0, out, offset, 16);
   }

   public static void baseFpsLimitTick() {
      PurescaleConfig cfg = PurescaleConfig.get();
      int cap = cfg.enabled ? cfg.baseFpsCap : 0;
      if (cap <= 0) {
         baseFpsPrevNanos = 0L;
      } else {
         long targetNs = 1000000000L / cap;
         long prev = baseFpsPrevNanos;
         if (prev == 0L) {
            baseFpsPrevNanos = System.nanoTime();
         } else {
            long deadline = prev + targetNs;

            long now;
            for (now = System.nanoTime(); now < deadline; now = System.nanoTime()) {
               long remaining = deadline - now;
               if (remaining > 2000000L) {
                  try {
                     Thread.sleep((remaining - 1000000L) / 1000000L);
                  } catch (InterruptedException e) {
                     Thread.currentThread().interrupt();
                     break;
                  }
               } else {
                  Thread.onSpinWait();
               }
            }

            baseFpsPrevNanos = now - deadline > targetNs * 4L ? now : deadline;
         }
      }
   }

   public static boolean dlssgActive() {
      return PurescaleConfig.get().wantsDlssgFrameGen() && Accord.generationPrete();
   }

   private static void dlssgPrepare(GpuDevice device, CommandEncoder enc, RenderTarget mainTarget) {
      dlssgPrepared = false;
      if (sceneTarget != null && sceneTarget.getDepthTexture() != null) {
         int lowW = sceneTarget.width;
         int lowH = sceneTarget.height;
         int outW = mainTarget.width;
         int outH = mainTarget.height;
         ensureDlssTargets(device, lowW, lowH, outW, outH);
         ensureDlssgHudless(device, outW, outH);
         if (!mvecReady || !depthCopyReady || mvecTarget == null || dlssDepthTarget == null || dlssgHudlessTarget == null) {
            dlssgTurnOff();
         } else if (!prepareNativeGeometry(device, enc, lowW, lowH)) {
            dlssgTurnOff();
         } else {
            int hw = Math.min(mainTarget.width, dlssgHudlessTarget.width);
            int hh = Math.min(mainTarget.height, dlssgHudlessTarget.height);
            enc.copyTextureToTexture(mainTarget.getColorTexture(), dlssgHudlessTarget.getColorTexture(), 0, 0, 0, 0, 0, hw, hh);
            dlssgLowW = lowW;
            dlssgLowH = lowH;
            dlssgOutW = outW;
            dlssgOutH = outH;
            dlssgPrepared = true;
         }
      } else {
         dlssgTurnOff();
      }
   }

   public static void dlssgFinishFrame(RenderTarget finalTarget) {
      Minecraft minecraft = Minecraft.getInstance();
      if (dlssgPrepared && dlssgActive() && finalTarget != null && minecraft.level != null && !minecraft.isPaused() && minecraft.gui.screen() == null) {
         dlssgPrepared = false;
         GpuDevice device = RenderSystem.getDevice();
         CommandEncoder enc = device.createCommandEncoder();
         GpuTextureView uiTex = uiAlphaPass(device, enc, finalTarget, dlssgOutW, dlssgOutH) ? dlssgUiTarget.getColorTextureView() : null;
         PurescaleConfig cfg = PurescaleConfig.get();
         packDlssCameraMatrices(dlssCameraMatrices);
         float jx = jitterActive() ? PurescaleJitter.pixelX() : 0.0F;
         float jy = jitterActive() ? PurescaleJitter.pixelY() : 0.0F;
         boolean reset = !dlssgHistoryValid;
         if (!PurescaleDLSSG.setConstants(dlssCameraMatrices, jx, jy, 1.0F, 1.0F, nativeProjection.m22() >= 0.0F, reset, dlssgFrameIndex)) {
            dlssgTurnOff();
         } else {
            boolean tagged = PurescaleDLSSG.tagBuffers(
               dlssDepthTarget.getColorTextureView(),
               mvecTarget.getColorTextureView(),
               dlssgHudlessTarget.getColorTextureView(),
               uiTex,
               dlssgLowW,
               dlssgLowH,
               dlssgOutW,
               dlssgOutH,
               0L,
               dlssgFrameIndex
            );
            if (!tagged) {
               dlssgTurnOff();
            } else {
               int want = PurescaleDLSSG.framesToGenerateFor(cfg.frameGenFactor());
               if (dlssgMaxGen > 0) {
                  want = Math.min(want, dlssgMaxGen);
               }

               if (!PurescaleDLSSG.setOptions(1, want)) {
                  dlssgTurnOff();
               } else {
                  dlssgOn = true;
                  dlssgHistoryValid = true;
                  long[] state = PurescaleDLSSG.getState();
                  if (state != null) {
                     dlssgMaxGen = (int)state[2];
                     if (state[0] != 0L) {
                        Purescale.LOGGER.warn("[SC Upscaler] DLSS-G runtime status=0x{} - disabling frame generation", Long.toHexString(state[0]));
                        dlssgTurnOff();
                        return;
                     }
                  }

                  PurescaleDLSSG.renderSubmitEnd(dlssgFrameIndex);
                  PurescaleDLSSG.presentMarkerStart(dlssgFrameIndex);
                  dlssgPresentPending = true;
               }
            }
         }
      } else {
         dlssgPrepared = false;
         dlssgTurnOff();
      }
   }

   private static boolean uiAlphaPass(GpuDevice device, CommandEncoder enc, RenderTarget finalTarget, int outW, int outH) {
      if (dlssgHudlessTarget != null && samplersReady()) {
         if (!uiAlphaTried) {
            uiAlphaReady = device.precompilePipeline(PurescaleShaders.UI_ALPHA).isValid();
            uiAlphaTried = true;
            if (!uiAlphaReady) {
               Purescale.LOGGER.warn("[SC Upscaler] UI-alpha pipeline compile failed; DLSS-G runs without a UI buffer");
            }
         }

         if (!uiAlphaReady) {
            return false;
         }

         if (dlssgUiTarget == null) {
            dlssgUiTarget = makeTarget("purescale_dlssg_ui", outW, outH, false, PurescaleRenderer.Fmt.RGBA8);
         } else if (dlssgUiTarget.width != outW || dlssgUiTarget.height != outH) {
            dlssgUiTarget.resize(outW, outH);
         }

         try (RenderPass pass = enc.createRenderPass(() -> "purescale/dlssg_ui_alpha", dlssgUiTarget.getColorTextureView(), NO_CLEAR)) {
            pass.setPipeline(PurescaleShaders.UI_ALPHA);
            bindTex(pass, "Final", finalTarget.getColorTextureView(), false);
            bindTex(pass, "Hudless", dlssgHudlessTarget.getColorTextureView(), false);
            draw(pass);
         }

         return true;
      } else {
         return false;
      }
   }

   private static void dlssgTurnOff() {
      if (dlssgOn) {
         PurescaleDLSSG.setOptions(0, 1);
         dlssgOn = false;
      }

      dlssgHistoryValid = false;
   }

   public static float nativePresentedFps() {
      return dlssgPresentedFps;
   }

   private static void dlssgMeasurePresentation() {
      long now = System.nanoTime();
      if (dlssgMetricWindowNs == 0L || now - dlssgMetricWindowNs > 2000000000L) {
         dlssgMetricWindowNs = now;
         dlssgPresentedCount = 0;
         dlssgRenderedCount = 0;
      }

      long[] state = PurescaleDLSSG.getState();
      dlssgRenderedCount++;
      dlssgPresentedCount = dlssgPresentedCount + (state != null && state[0] == 0L ? Math.max(1, Math.min(6, (int)state[1])) : 1);
      long elapsed = now - dlssgMetricWindowNs;
      if (elapsed >= 500000000L) {
         dlssgRenderedFps = dlssgRenderedCount * 1.0E9F / (float)elapsed;
         dlssgPresentedFps = dlssgPresentedCount * 1.0E9F / (float)elapsed;
         dlssgMetricWindowNs = now;
         dlssgPresentedCount = 0;
         dlssgRenderedCount = 0;
      }
   }

   /** Le choix du joueur, même pendant que la génération DLSS a coupé la synchronisation verticale. */
   public static boolean vsyncChoisie() {
      return dlssgSavedVsync != null ? dlssgSavedVsync : Minecraft.getInstance().options.enableVsync().get();
   }

   public static void restoreNativePresentationSettings() {
      if (dlssgSavedVsync != null) {
         Minecraft.getInstance().options.enableVsync().set(dlssgSavedVsync);
         dlssgSavedVsync = null;
      }
   }

   public static void dlssgEndFrame() {
      if (dlssgPresentPending) {
         PurescaleDLSSG.presentMarkerEnd(dlssgFrameIndex);
         dlssgMeasurePresentation();
         dlssgPresentPending = false;
      } else if (dlssgOn) {
         dlssgTurnOff();
      }
   }

   public static void dlssgBeginFrame() {
      nativeGeometryReady = false;
      PurescaleOpenGLFG.beginFrame();
      if (dlssgActive() && PurescaleDLSSG.ensureAvailable()) {
         long[] state = PurescaleDLSSG.getState();
         Options options = Minecraft.getInstance().options;
         if (state != null && state[4] == 0L && options.enableVsync().get()) {
            if (dlssgSavedVsync == null) {
               dlssgSavedVsync = true;
            }

            options.enableVsync().set(false);
            Accord.message("sc_upscaler.message.vsync");
         }

         dlssgFrameIndex++;
         PurescaleDLSSG.simulationStart(dlssgFrameIndex);
      } else {
         restoreNativePresentationSettings();
         dlssgPresentedFps = 0.0F;
         dlssgRenderedFps = 0.0F;
         dlssgMetricWindowNs = 0L;
      }
   }

   public static void dlssgBeginRender() {
      if (dlssgActive() && PurescaleDLSSG.isAvailable()) {
         PurescaleDLSSG.renderSubmitStart(dlssgFrameIndex);
      }
   }

   private static void ensureDlssgHudless(GpuDevice device, int outW, int outH) {
      if (dlssgHudlessTarget == null) {
         dlssgHudlessTarget = makeTarget("purescale_dlssg_hudless", outW, outH, false, PurescaleRenderer.Fmt.RGBA8);
      } else if (dlssgHudlessTarget.width != outW || dlssgHudlessTarget.height != outH) {
         dlssgHudlessTarget.resize(outW, outH);
      }
   }

   public static boolean frameGenBegin(RenderTarget mainTarget) {
      PurescaleConfig cfg = PurescaleConfig.get();
      long now = System.nanoTime();
      if (cfg.fgEngine != PurescaleConfig.FgEngine.DLSS_FG && !frameGenBroken && cfg.isFrameGenActive()) {
         if (fgPairCount > 0 && fgLastRealPresentNs > 0L && now - fgLastRealPresentNs > 500000000L) {
            fgPairCount = 0;
            consecutiveGenerated = 0;
         }

         maybeWarnFgPresentCap();
         int factor = cfg.frameGenFactor();
         if (fgPairCount >= 2 && factor >= 2 && consecutiveGenerated < factor - 1) {
            if (cfg.fgPacing) {
               paceGeneratedFrame(factor, now);
            }

            try {
               GpuDevice device = RenderSystem.getDevice();
               CommandEncoder enc = device.createCommandEncoder();
               if (presentInterpolated(device, enc, mainTarget)) {
                  consecutiveGenerated++;
                  if (PROFILE) {
                     profGen++;
                     profPresentTick();
                  }

                  applyBfiIfDark(device, enc, mainTarget);
                  return true;
               }
            } catch (Throwable t) {
               frameGenBroken = true;
               Purescale.LOGGER.error("[SC Upscaler] Frame-gen interpolation failed; disabling it for this session", t);
            }

            fgRealStartNs = System.nanoTime();
            return false;
         } else {
            fgRealStartNs = now;
            return false;
         }
      } else {
         fgPairCount = 0;
         consecutiveGenerated = 0;
         return false;
      }
   }

   private static void paceGeneratedFrame(int factor, long now) {
      if (fgLastRealPresentNs > 0L && !(fgCycleMs <= 0.1F) && factor >= 2) {
         if (!(1000.0F / fgCycleMs > 144.0F)) {
            long cycleNs = (long)(fgCycleMs * 1000000.0F);
            long slotNs = cycleNs / factor;
            long target = fgLastRealPresentNs + (consecutiveGenerated + 1) * slotNs;
            long wait = target - now;
            if (wait > 0L) {
               sleepNanos(Math.min(wait, cycleNs));
            }
         }
      }
   }

   public static void frameGenDepthConvention(boolean reversed) {
      fgReverseZ = reversed;
   }

   public static void frameGenStashCamera(Matrix4f viewProj, double camX, double camY, double camZ, float camYaw, float camPitch) {
      fgPendingVp.set(viewProj);
      fgPendX = camX;
      fgPendY = camY;
      fgPendZ = camZ;
      fgPendYaw = camYaw;
      fgPendPitch = camPitch;
      fgPendingValid = true;
   }

   private static boolean isStaticPair() {
      float dyaw = fgYawB - fgYawA;
      dyaw -= 360.0F * Math.round(dyaw / 360.0F);
      float dpitch = fgPitchB - fgPitchA;
      double dx = fgPosBX - fgPosAX;
      double dy = fgPosBY - fgPosAY;
      double dz = fgPosBZ - fgPosAZ;
      double move = Math.sqrt(dx * dx + dy * dy + dz * dz);
      return Math.abs(dyaw) < 0.03F && Math.abs(dpitch) < 0.03F && move < 0.0015;
   }

   private static boolean isFlickPair() {
      float dyaw = fgYawB - fgYawA;
      dyaw -= 360.0F * Math.round(dyaw / 360.0F);
      float dpitch = fgPitchB - fgPitchA;
      return dyaw * dyaw + dpitch * dpitch > 100.0F;
   }

   private static void sleepNanos(long nanos) {
      long end = System.nanoTime() + nanos;
      long ms = nanos / 1000000L;
      if (ms > 1L) {
         try {
            Thread.sleep(ms - 1L);
         } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
         }
      }

      while (System.nanoTime() < end) {
         Thread.onSpinWait();
      }
   }

   private static void updateFgFactorCeiling(PurescaleConfig cfg) {
      if (cfg.fgMinRealFps > 0 && !(fgCycleMs <= 0.1F)) {
         int factor = Math.max(1, cfg.frameGenFactor());
         float realFps = 1000.0F / fgCycleMs;
         if (realFps >= cfg.fgMinRealFps) {
            cfg.fgFactorCeiling = Math.min(10, factor + 1);
         } else if (factor > 1) {
            cfg.fgFactorCeiling = factor - 1;
         }
      } else {
         cfg.fgFactorCeiling = 10;
      }
   }

   public static void updateDynamicFrameGenFactor(PurescaleConfig cfg) {
      float naturalFps = 1000.0F / Math.max(1.0F, fgRenderMs);
      int chosen = 4;

      for (int f = 2; f <= 4; f++) {
         float presented = naturalFps * (f * f) / (2.0F * f - 1.0F);
         if (presented >= cfg.targetFps.value) {
            chosen = f;
            break;
         }
      }

      cfg.dynamicFgFactor = chosen;
   }

   private static boolean presentInterpolated(GpuDevice device, CommandEncoder enc, RenderTarget out) {
      if (interpReady && fgPairCount >= 2 && fgColorA != null && fgColorB != null && sceneTarget != null && sceneTarget.getDepthTextureView() != null) {
         PurescaleConfig cfg = PurescaleConfig.get();
         long now = System.nanoTime();
         PurescaleConfig.FgEngine userEng = cfg.fgEngine;
         PurescaleConfig.FgEngine eng = resolveEngine(cfg);
         boolean live = eng == PurescaleConfig.FgEngine.REPROJECTION && liveViewAngles();
         boolean quickTurnGuard = cfg.fgQuickTurnGuard && userEng != PurescaleConfig.FgEngine.FLUID;
         boolean staticHold = eng == PurescaleConfig.FgEngine.REPROJECTION
            && isStaticPair()
            && (!live || Math.abs(Mth.wrapDegrees(fgLiveAngles[0] - fgYawB)) < 0.03F && Math.abs(fgLiveAngles[1] - fgPitchB) < 0.03F);
         if (!staticHold && (!quickTurnGuard || live || !isFlickPair())) {
            float liveMode = 0.0F;
            double midX;
            double midY;
            double midZ;
            Matrix4f invMid;
            float frac;
            if (live) {
               FG_Q_B.rotationYXZ((float) Math.PI - fgYawB * (float) (Math.PI / 180.0), -fgPitchB * (float) (Math.PI / 180.0), 0.0F);
               FG_Q_LIVE.rotationYXZ((float) Math.PI - fgLiveAngles[0] * (float) (Math.PI / 180.0), -fgLiveAngles[1] * (float) (Math.PI / 180.0), 0.0F)
                  .conjugate();
               FG_Q_B.mul(FG_Q_LIVE, FG_Q_DELTA);
               FG_M_MID.set(fgVpB).mul(FG_M_DELTA.rotation(FG_Q_DELTA));
               invMid = FG_M_INV.set(FG_M_MID);
               if (invMid.determinant() == 0.0F) {
                  return false;
               }

               invMid.invert();
               float predict = 0.0F;
               if (cfg.reprojectQuality != PurescaleConfig.FgReprojectQuality.STANDARD && fgLastRealPresentNs > 0L && fgCycleMs > 0.1F) {
                  predict = (float)(now - fgLastRealPresentNs) / (fgCycleMs * 1000000.0F);
               }

               predict = Math.max(0.0F, Math.min(1.0F, predict));
               midX = fgPosBX + (fgPosBX - fgPosAX) * predict;
               midY = fgPosBY + (fgPosBY - fgPosAY) * predict;
               midZ = fgPosBZ + (fgPosBZ - fgPosAZ) * predict;
               frac = 1.0F;
               liveMode = 1.0F;
            } else {
               float rawFrac = 0.0F;
               if (fgLastRealPresentNs > 0L && fgCycleMs > 0.1F) {
                  rawFrac = (float)(now - fgLastRealPresentNs) / (fgCycleMs * 1000000.0F);
               }

               rawFrac = Math.max(0.0F, rawFrac);
               if (cfg.frameWarp) {
                  frac = Math.min(1.6F, rawFrac * 2.1F);
               } else {
                  frac = Math.min(1.0F, rawFrac);
               }

               if (cfg.fgRealisticLatency) {
                  int extraGen = Math.max(0, cfg.frameGenGenerated() - 1);
                  frac = Math.max(0.0F, frac - 0.18F * extraGen);
               }

               FG_M_MID.set(fgVpA).lerp(fgVpB, frac);
               invMid = FG_M_INV.set(FG_M_MID);
               if (invMid.determinant() == 0.0F) {
                  return false;
               }

               invMid.invert();
               midX = fgPosAX + (fgPosBX - fgPosAX) * frac;
               midY = fgPosAY + (fgPosBY - fgPosAY) * frac;
               midZ = fgPosAZ + (fgPosBZ - fgPosAZ) * frac;
            }

            if (PROFILE) {
               profFracMin = Math.min(profFracMin, frac);
               profFracMax = Math.max(profFracMax, frac);
            }

            float zZeroToOne = zZeroToOne(device);
            float liveModeF = liveMode;

            try (MemoryStack stack = MemoryStack.stackPush()) {
               ByteBuffer data = Std140Builder.onStack(stack, INTERP_UBO_SIZE)
                  .putMat4f(invMid)
                  .putMat4f(fgVpA)
                  .putMat4f(fgVpB)
                  .putVec4((float)(midX - fgPosAX), (float)(midY - fgPosAY), (float)(midZ - fgPosAZ), 0.0F)
                  .putVec4((float)(midX - fgPosBX), (float)(midY - fgPosBY), (float)(midZ - fgPosBZ), 0.0F)
                  .putVec4(zZeroToOne, 0.0F, frac, liveModeF)
                  .putVec4(cinematicGuard(cfg, userEng), cfg.fgEdgeFill ? 1.0F : 0.0F, cfg.reprojectQuality.ordinal(), fgReverseZ ? 1.0F : 0.0F)
                  .get();
               enc.writeToBuffer(interpUbo.slice(), data);
            }

            RenderPipeline interpPipe = eng == PurescaleConfig.FgEngine.OPTICAL_FLOW && interpFlowReady && liveMode < 0.5F
               ? PurescaleShaders.INTERP_FLOW
               : PurescaleShaders.INTERP;

            try (RenderPass pass = enc.createRenderPass(() -> "purescale/framegen_interp", out.getColorTextureView(), NO_CLEAR)) {
               pass.setPipeline(interpPipe);
               bindTex(pass, "ColorA", fgColorA.getColorTextureView(), true);
               bindTex(pass, "ColorB", fgColorB.getColorTextureView(), true);
               bindTex(pass, "DepthB", sceneTarget.getDepthTextureView(), false);
               bindTex(pass, "DepthA", fgDepthReady && fgDepthA != null ? fgDepthA.getColorTextureView() : sceneTarget.getDepthTextureView(), false);
               pass.setUniform("InterpConfig", interpUbo);
               draw(pass);
            }

            applyFgClean(device, enc, out);
            return true;
         } else {
            int sw = Math.min(fgColorB.width, out.width);
            int sh = Math.min(fgColorB.height, out.height);
            enc.copyTextureToTexture(fgColorB.getColorTexture(), out.getColorTexture(), 0, 0, 0, 0, 0, sw, sh);
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean presentCapActive() {
      Minecraft mc = Minecraft.getInstance();
      return mc != null && mc.options != null ? mc.options.enableVsync().get() || mc.options.framerateLimit().get() <= 250 : false;
   }

   private static void maybeWarnFgPresentCap() {
      if (!fgCapWarned) {
         Minecraft mc = Minecraft.getInstance();
         if (mc != null && mc.options != null) {
            boolean vsync = mc.options.enableVsync().get();
            int limit = mc.options.framerateLimit().get();
            if (vsync || limit <= 250) {
               fgCapWarned = true;
               Purescale.LOGGER
                  .info(
                     "[SC Upscaler] Frame gen: a present cap is active ({}). Presented FPS is capped, so frame gen cannot raise it - the real (motion) rate becomes cap/factor. Turn VSync OFF and set Max Framerate to Unlimited for frame gen to actually add frames.",
                     vsync ? "VSync on" : "Max Framerate " + limit
                  );
               Accord.message("sc_upscaler.message.plafond");
            }
         }
      }
   }

   private static PurescaleConfig.FgEngine resolveEngine(PurescaleConfig cfg) {
      PurescaleConfig.FgEngine e = cfg.fgEngine;
      float motion = PurescaleFrameHistory.lastMotionPixels();
      switch (e) {
         case ADAPTIVE:
            if (motion > 5.0F) {
               adaptiveLive = true;
            } else if (motion < 2.0F) {
               adaptiveLive = false;
            }

            return adaptiveLive ? PurescaleConfig.FgEngine.REPROJECTION : PurescaleConfig.FgEngine.INTERPOLATION;
         case SMART:
            if (motion > 5.0F) {
               adaptiveLive = true;
            } else if (motion < 2.0F) {
               adaptiveLive = false;
            }

            if (adaptiveLive) {
               return PurescaleConfig.FgEngine.REPROJECTION;
            }

            return motion > 2.0F ? PurescaleConfig.FgEngine.OPTICAL_FLOW : PurescaleConfig.FgEngine.INTERPOLATION;
         case HYBRID:
            if (motion > 5.0F) {
               adaptiveLive = true;
            } else if (motion < 2.0F) {
               adaptiveLive = false;
            }

            return adaptiveLive ? PurescaleConfig.FgEngine.REPROJECTION : PurescaleConfig.FgEngine.OPTICAL_FLOW;
         case FLUID:
            return PurescaleConfig.FgEngine.OPTICAL_FLOW;
         case CINEMATIC:
            return PurescaleConfig.FgEngine.INTERPOLATION;
         default:
            return e;
      }
   }

   private static float cinematicGuard(PurescaleConfig cfg, PurescaleConfig.FgEngine userEng) {
      float g = Math.max(0.0F, Math.min(1.0F, cfg.fgArtifactGuard));
      if (userEng == PurescaleConfig.FgEngine.CINEMATIC) {
         g = Math.max(g, 0.6F);
      }

      return g;
   }

   private static boolean liveViewAngles() {
      Minecraft mc = Minecraft.getInstance();
      if (mc == null) {
         return false;
      }

      Entity e = mc.getCameraEntity();
      if (e == null) {
         e = mc.player;
      }

      if (e == null) {
         return false;
      }

      fgLiveAngles[0] = e.getViewYRot(1.0F);
      fgLiveAngles[1] = e.getViewXRot(1.0F);
      return true;
   }

   private static void frameGenCompleteReal(GpuDevice device, CommandEncoder enc, RenderTarget mainTarget) {
      if (PurescaleConfig.get().fgEngine == PurescaleConfig.FgEngine.DLSS_FG) {
         fgPairCount = 0;
         if (dlssgActive()) {
            dlssgPrepare(device, enc, mainTarget);
         } else {
            dlssgTurnOff();
         }
      } else {
         frameGenRollAndPresent(device, enc, mainTarget);
         applyBfiIfDark(device, enc, mainTarget);
      }
   }

   private static void frameGenRollAndPresent(GpuDevice device, CommandEncoder enc, RenderTarget mainTarget) {
      PurescaleConfig cfg = PurescaleConfig.get();
      if (cfg.fgEngine != PurescaleConfig.FgEngine.DLSS_FG && !frameGenBroken && cfg.isFrameGenActive()) {
         try {
            ensureInterpResources(device, mainTarget.width, mainTarget.height);
            long now = System.nanoTime();
            if (fgRealStartNs > 0L) {
               float renderMs = (float)(now - fgRealStartNs) / 1000000.0F;
               if (renderMs > 0.0F && renderMs < 1000.0F) {
                  fgRenderMs = fgRenderMs * 0.85F + renderMs * 0.15F;
               }
            }

            if (fgLastRealPresentNs > 0L) {
               float cycleMs = (float)(now - fgLastRealPresentNs) / 1000000.0F;
               if (cycleMs > 0.0F && cycleMs < 1000.0F) {
                  fgCycleMs = fgCycleMs * 0.85F + cycleMs * 0.15F;
               }
            }

            fgLastRealPresentNs = now;
            updateFgFactorCeiling(cfg);
            consecutiveGenerated = 0;
            if (PROFILE) {
               profReal++;
               profPresentTick();
            }

            if (!interpReady || fgColorA == null || fgColorB == null) {
               fgPairCount = 0;
               return;
            }

            if (fgPendingValid) {
               TextureTarget swap = fgColorA;
               fgColorA = fgColorB;
               fgColorB = swap;
               TextureTarget dswap = fgDepthA;
               fgDepthA = fgDepthB;
               fgDepthB = dswap;
               fgVpA.set(fgVpB);
               fgPosAX = fgPosBX;
               fgPosAY = fgPosBY;
               fgPosAZ = fgPosBZ;
               fgYawA = fgYawB;
               fgPitchA = fgPitchB;
               fgVpB.set(fgPendingVp);
               fgPosBX = fgPendX;
               fgPosBY = fgPendY;
               fgPosBZ = fgPendZ;
               fgYawB = fgPendYaw;
               fgPitchB = fgPendPitch;
               fgPendingValid = false;
               int w = Math.min(fgColorB.width, mainTarget.width);
               int h = Math.min(fgColorB.height, mainTarget.height);
               enc.copyTextureToTexture(mainTarget.getColorTexture(), fgColorB.getColorTexture(), 0, 0, 0, 0, 0, w, h);
               fgDepthCopy(enc, fgDepthB);
               fgPairCount = Math.min(2, fgPairCount + 1);
            }
         } catch (Throwable t) {
            frameGenBroken = true;
            Purescale.LOGGER.error("[SC Upscaler] Frame-gen snapshot failed; disabling it for this session", t);
         }
      } else {
         fgPairCount = 0;
         fgPendingValid = false;
      }
   }

   private static void ensureInterpResources(GpuDevice device, int w, int h) {
      if (!interpReady) {
         interpReady = device.precompilePipeline(PurescaleShaders.INTERP).isValid();
         if (!interpReady) {
            Purescale.LOGGER.error("[SC Upscaler] Frame-gen interpolation pipeline compile failed");
            return;
         }
      }

      if (PurescaleConfig.get().mayUseOpticalFlow() && !interpFlowTried) {
         interpFlowReady = device.precompilePipeline(PurescaleShaders.INTERP_FLOW).isValid();
         interpFlowTried = true;
         if (!interpFlowReady) {
            Purescale.LOGGER.warn("[SC Upscaler] Optical-flow interpolation shader failed to compile; using camera-reprojection frame gen");
         }
      }

      if (linearSampler == null) {
         linearSampler = device.createSampler(
            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty()
         );
      }

      if (interpUbo == null) {
         interpUbo = device.createBuffer(() -> "purescale/interp_ubo", 136, INTERP_UBO_SIZE);
      }

      if (fgColorA == null) {
         fgColorA = makeTarget("purescale_fg_a", w, h, false, PurescaleRenderer.Fmt.RGBA8);
      } else if (fgColorA.width != w || fgColorA.height != h) {
         fgColorA.resize(w, h);
         fgPairCount = 0;
      }

      if (fgColorB == null) {
         fgColorB = makeTarget("purescale_fg_b", w, h, false, PurescaleRenderer.Fmt.RGBA8);
      } else if (fgColorB.width != w || fgColorB.height != h) {
         fgColorB.resize(w, h);
         fgPairCount = 0;
      }

      if (!depthCopyTried) {
         depthCopyReady = device.precompilePipeline(PurescaleShaders.DEPTH_COPY).isValid();
         depthCopyTried = true;
         if (!depthCopyReady) {
            Purescale.LOGGER.warn("[SC Upscaler] Depth-copy pipeline compile failed; frame-gen hand guard disabled");
         }
      }

      if (depthCopyReady) {
         if (depthCopyUbo == null) {
            depthCopyUbo = device.createBuffer(() -> "purescale/depth_copy_ubo", 136, UBO_SIZE);
         }

         if (fgDepthA == null) {
            fgDepthA = makeTarget("purescale_fg_depth_a", w, h, false, PurescaleRenderer.Fmt.R32F);
         } else if (fgDepthA.width != w || fgDepthA.height != h) {
            fgDepthA.resize(w, h);
            fgPairCount = 0;
         }

         if (fgDepthB == null) {
            fgDepthB = makeTarget("purescale_fg_depth_b", w, h, false, PurescaleRenderer.Fmt.R32F);
         } else if (fgDepthB.width != w || fgDepthB.height != h) {
            fgDepthB.resize(w, h);
            fgPairCount = 0;
         }

         fgDepthReady = true;
      } else {
         fgDepthReady = false;
      }
   }

   private static void fgDepthCopy(CommandEncoder enc, TextureTarget dst) {
      if (fgDepthReady && dst != null && depthCopyUbo != null && samplersReady() && sceneTarget != null && sceneTarget.getDepthTextureView() != null) {
         int dw = dst.width;
         int dh = dst.height;

         try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, UBO_SIZE).putVec4(dw, dh, dw, dh).putFloat(0.0F).get();
            enc.writeToBuffer(depthCopyUbo.slice(), data);
         }

         try (RenderPass pass = enc.createRenderPass(() -> "purescale/fg_depth_copy", dst.getColorTextureView(), NO_CLEAR)) {
            pass.setPipeline(PurescaleShaders.DEPTH_COPY);
            bindTex(pass, "InSampler", sceneTarget.getDepthTextureView(), false);
            pass.setUniform("FsrConfig", depthCopyUbo);
            draw(pass);
         }
      }
   }

   public static void dispose() {
      releaseGpuResources();
   }

   private static void releaseGpuResources() {
      PasseMouvement.fermer();
      PasseMemoire.fermer();
      insideLevel = false;
      if (sceneTarget != null) {
         sceneTarget.destroyBuffers();
         sceneTarget = null;
      }

      if (easuTarget != null) {
         easuTarget.destroyBuffers();
         easuTarget = null;
      }

      if (fgColorA != null) {
         fgColorA.destroyBuffers();
         fgColorA = null;
      }

      if (fgColorB != null) {
         fgColorB.destroyBuffers();
         fgColorB = null;
      }

      if (fgDepthA != null) {
         fgDepthA.destroyBuffers();
         fgDepthA = null;
      }

      if (fgDepthB != null) {
         fgDepthB.destroyBuffers();
         fgDepthB = null;
      }

      fgDepthReady = false;

      if (postA != null) {
         postA.destroyBuffers();
         postA = null;
      }

      if (bfiScratch != null) {
         bfiScratch.destroyBuffers();
         bfiScratch = null;
      }

      if (fgCleanScratch != null) {
         fgCleanScratch.destroyBuffers();
         fgCleanScratch = null;
      }

      dlssgTurnOff();
      PurescaleDLSSG.shutdown();
      if (dlssgHudlessTarget != null) {
         dlssgHudlessTarget.destroyBuffers();
         dlssgHudlessTarget = null;
      }

      if (dlssgUiTarget != null) {
         dlssgUiTarget.destroyBuffers();
         dlssgUiTarget = null;
      }

      PurescaleDLSS.shutdown();
      PurescaleFSR41.shutdown();
      libererVendeur();

      if (easuUbo != null) {
         easuUbo.close();
         easuUbo = null;
      }

      if (compareUbo != null) {
         compareUbo.close();
         compareUbo = null;
      }

      if (bfiUbo != null) {
         bfiUbo.close();
         bfiUbo = null;
      }

      if (fgCleanUbo != null) {
         fgCleanUbo.close();
         fgCleanUbo = null;
      }

      if (mvecUbo != null) {
         mvecUbo.close();
         mvecUbo = null;
      }

      if (depthCopyUbo != null) {
         depthCopyUbo.close();
         depthCopyUbo = null;
      }

      if (rcasUbo != null) {
         rcasUbo.close();
         rcasUbo = null;
      }

      if (interpUbo != null) {
         interpUbo.close();
         interpUbo = null;
      }

      if (pointSampler != null) {
         pointSampler.close();
         pointSampler = null;
      }

      if (linearSampler != null) {
         linearSampler.close();
         linearSampler = null;
      }

      fgPairCount = 0;
      fgPendingValid = false;
      consecutiveGenerated = 0;
   }

   public static void requestReset() {
      PasseMemoire.oublier();
      dlssHistoryValid = false;
      dlssgHistoryValid = false;
      fgPendingValid = false;
      fgPairCount = 0;
      consecutiveGenerated = 0;
      frameGenBroken = false;
      paceLastReleaseNs = 0L;
      sceneAppliedW = 0;
      sceneAppliedH = 0;
   }

   private static void ensureResources(int lowW, int lowH) {
      GpuDevice device = RenderSystem.getDevice();
      if (!pipelinesReady) {
         boolean easuOk = device.precompilePipeline(PurescaleShaders.EASU).isValid();
         boolean rcasOk = device.precompilePipeline(PurescaleShaders.RCAS).isValid();
         pipelinesReady = easuOk && rcasOk;
         if (!pipelinesReady) {
            Purescale.LOGGER.error("[SC Upscaler] FSR pipeline compile failed (easu={}, rcas={})", easuOk, rcasOk);
         }
      }

      if (pointSampler == null) {
         pointSampler = device.createSampler(
            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, 1, OptionalDouble.empty()
         );
      }

      if (linearSampler == null) {
         linearSampler = device.createSampler(
            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty()
         );
      }

      if (easuUbo == null) {
         easuUbo = device.createBuffer(() -> "purescale/easu_ubo", 136, UBO_SIZE);
      }

      if (rcasUbo == null) {
         rcasUbo = device.createBuffer(() -> "purescale/rcas_ubo", 136, UBO_SIZE);
      }

      if (sceneTarget == null) {
         sceneTarget = new CibleScene(lowW, lowH);
      } else if (sceneTarget.width != lowW || sceneTarget.height != lowH) {
         sceneTarget.resize(lowW, lowH);
      }
   }

   private enum Fmt {
      RGBA8,
      RG16F,
      R32F;
   }
}
