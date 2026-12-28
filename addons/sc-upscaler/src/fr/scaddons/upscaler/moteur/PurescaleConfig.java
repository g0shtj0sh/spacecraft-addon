package fr.scaddons.upscaler.moteur;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class PurescaleConfig {
   public static final boolean SUPPORTS_TEMPORAL = true;
   public static final boolean SUPPORTS_FRAME_GEN = true;
   public static final boolean SUPPORTS_DLSS = true;
   /* Écrits dans config/sc-upscaler.json : les seuls réglages offerts au joueur. Le reste (transient) garde la valeur d'origine. */
   public boolean enabled = false;
   public PurescaleConfig.UpscaleMode mode = PurescaleConfig.UpscaleMode.XAIS2_ULTRA;
   public PurescaleConfig.Quality quality = PurescaleConfig.Quality.QUALITY;
   public transient float customRenderScale = 0.667F;
   public float sharpness = 0.5F;
   public transient boolean outputSharpen = false;
   public transient float outputSharpenStrength = 0.5F;
   public transient boolean motionSharpen = false;
   public transient float motionSharpenStrength = 0.0F;
   public transient boolean motionSharpenCamera = false;
   public transient boolean spatialReproject = false;
   public PurescaleConfig.TargetFps targetFps = PurescaleConfig.TargetFps.FPS60;
   public transient float dynamicScale = 0.667F;
   public boolean showOverlay = false;
   /** Les réglages d'image de ce fichier sont ceux d'avec shader ; ceux de l'autre cas attendent dans {@code autre}. */
   public boolean shader = false;
   public PurescaleConfig.Jeu autre;
   public transient boolean motionAdaptive = false;
   public transient boolean staticRefine = false;
   public transient boolean fxaa = false;
   public transient boolean rayReconDenoise = false;
   public transient PurescaleConfig.FrameGen frameGen = PurescaleConfig.FrameGen.OFF;
   public int fgFactor = 1;
   public static final int FG_FACTOR_MAX = 10;
   public transient int baseFpsCap = 0;
   public transient boolean fgMotionResolution = true;
   public transient boolean fgPacing = true;
   public transient boolean gpuQueueLimit = true;
   public transient float lodBiasExtra = -0.5F;
   /** Textures du terrain moins forcées, pour celles qui scintillent. */
   public boolean softTextures = false;
   public transient boolean xaisThinLocks = true;
   public transient int fgMinRealFps = 0;
   public transient int dynamicFgFactor = 2;
   public transient float motionScale = 1.0F;
   public transient float staticProgress = 0.0F;
   public transient boolean autoFgEngaged = false;
   public transient boolean peekNative = false;
   public transient boolean compareView = false;
   public transient boolean benchmarkActive = false;
   public transient boolean frameWarp = true;
   public transient boolean liveReproject = false;
   public transient boolean opticalFlow = false;
   public PurescaleConfig.FgEngine fgEngine = PurescaleConfig.FgEngine.INTERPOLATION;
   public transient PurescaleConfig.FgReprojectQuality reprojectQuality = PurescaleConfig.FgReprojectQuality.BALANCED;
   public transient boolean fgQuickTurnGuard = true;
   public transient float fgArtifactGuard = 0.5F;
   public transient boolean fgEdgeFill = true;
   public transient boolean fgDenoise = false;
   public transient float fgDenoiseStrength = 0.5F;
   public transient boolean fgClarity = false;
   public transient float fgClarityStrength = 0.5F;
   public transient boolean fgRealisticLatency = true;
   public transient boolean framePacing = false;
   public transient boolean bfi = false;
   public transient float bfiStrength = 0.0F;
   public transient boolean vibrance = false;
   public transient float vibranceStrength = 0.4F;
   public transient float historyStrength = 1.0F;
   public transient float ghostReduction = 0.5F;
   public transient boolean handMvec = true;
   public transient int fgFactorCeiling = 10;
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static PurescaleConfig instance;

   /** Réglages d'image gardés à part avec et sans shader. */
   public record Jeu(PurescaleConfig.UpscaleMode mode, PurescaleConfig.Quality quality, PurescaleConfig.TargetFps targetFps, float sharpness, boolean softTextures) {
   }

   /** Vrai si les réglages viennent de changer : ceux du cas quitté sont rangés, ceux de l'autre repris. */
   public boolean utiliser(boolean avecShader) {
      if (this.shader == avecShader) {
         return false;
      }

      // Mesuré avec Photon : Intégré va aussi vite que FSR 1. Même départ avec et sans shader.
      PurescaleConfig.Jeu a = this.autre != null
         ? this.autre
         : new PurescaleConfig.Jeu(PurescaleConfig.UpscaleMode.XAIS2_ULTRA, PurescaleConfig.Quality.QUALITY, this.targetFps, 0.5F, false);
      this.autre = new PurescaleConfig.Jeu(this.mode, this.quality, this.targetFps, this.sharpness, this.softTextures);
      this.shader = avecShader;
      this.mode = a.mode;
      this.quality = a.quality;
      this.targetFps = a.targetFps;
      this.sharpness = a.sharpness;
      this.softTextures = a.softTextures;
      this.normaliser();
      return true;
   }

   public float effectiveRenderScale() {
      if (this.isVendorUpscaler()) {
         return switch (this.quality) {
            case NATIVE_AA -> 1.0F;
            default -> 0.6666667F;
            case BALANCED -> this.mode == PurescaleConfig.UpscaleMode.DLSS ? 0.58F : 0.58823526F;
            case PERFORMANCE -> 0.5F;
            case ULTRA_PERFORMANCE -> 0.33333334F;
         };
      } else {
         if (this.isSupersample()) {
            return this.quality.scale;
         }

         float s;
         if (this.quality == PurescaleConfig.Quality.CUSTOM) {
            s = Math.max(0.01F, Math.min(1.0F, this.customRenderScale));
         } else {
            if (this.quality == PurescaleConfig.Quality.DYNAMIC) {
               s = this.dynamicScale;
            } else {
               s = this.quality.scale;
            }

            s = Math.max(0.33F, Math.min(1.0F, s));
         }

         return s;
      }
   }

   public float historyStrengthFactor() {
      return Math.max(0.0F, Math.min(1.0F, this.historyStrength));
   }

   public float ghostMultiplier() {
      return 0.5F + 1.5F * Math.max(0.0F, Math.min(1.0F, this.ghostReduction));
   }

   public boolean isSupersample() {
      return this.quality == PurescaleConfig.Quality.SSAA_2X
         || this.quality == PurescaleConfig.Quality.SSAA_15X
         || this.quality == PurescaleConfig.Quality.SSAA_125X;
   }

   public boolean isNativeAa() {
      return this.quality == PurescaleConfig.Quality.NATIVE_AA;
   }

   public boolean isFrameGenActive() {
      if (this.peekNative || this.compareView || this.benchmarkActive) {
         return false;
      } else {
         return this.enabled
            && this.fgFactor >= 2
            && (this.fgEngine != PurescaleConfig.FgEngine.DLSS_FG || Accord.generationPrete());
      }
   }

   public boolean wantsDlssgFrameGen() {
      return this.fgEngine == PurescaleConfig.FgEngine.DLSS_FG && this.isFrameGenActive();
   }

   public boolean isLiveReproject() {
      return this.fgEngine == PurescaleConfig.FgEngine.REPROJECTION;
   }

   public boolean isOpticalFlow() {
      return this.fgEngine == PurescaleConfig.FgEngine.OPTICAL_FLOW;
   }

   public boolean mayUseOpticalFlow() {
      return this.fgEngine == PurescaleConfig.FgEngine.OPTICAL_FLOW
         || this.fgEngine == PurescaleConfig.FgEngine.SMART
         || this.fgEngine == PurescaleConfig.FgEngine.HYBRID
         || this.fgEngine == PurescaleConfig.FgEngine.FLUID;
   }

   public boolean isTemporalMode() {
      return this.isVendorUpscaler()
         || this.mode == PurescaleConfig.UpscaleMode.FSR3
         || this.mode == PurescaleConfig.UpscaleMode.XAIS1
         || this.mode == PurescaleConfig.UpscaleMode.XAIS2_ULTRA
         || this.mode == PurescaleConfig.UpscaleMode.DLAA
         || this.mode == PurescaleConfig.UpscaleMode.XESS;
   }

   public void normalizeVendorQuality() {
      if (this.isVendorUpscaler()
         && this.quality != PurescaleConfig.Quality.NATIVE_AA
         && this.quality != PurescaleConfig.Quality.QUALITY
         && this.quality != PurescaleConfig.Quality.BALANCED
         && this.quality != PurescaleConfig.Quality.PERFORMANCE
         && this.quality != PurescaleConfig.Quality.ULTRA_PERFORMANCE) {
         this.quality = PurescaleConfig.Quality.QUALITY;
      }
   }

   public boolean isVendorUpscaler() {
      return this.mode == PurescaleConfig.UpscaleMode.DLSS || this.mode == PurescaleConfig.UpscaleMode.FSR41;
   }

   public boolean isNativePostMode() {
      return this.mode == PurescaleConfig.UpscaleMode.DLAA || this.mode == PurescaleConfig.UpscaleMode.SHARPEN;
   }

   public boolean staticRefineActive() {
      return false;
   }

   public boolean isSimpleSpatial() {
      return this.mode == PurescaleConfig.UpscaleMode.NEAREST
         || this.mode == PurescaleConfig.UpscaleMode.BILINEAR
         || this.mode == PurescaleConfig.UpscaleMode.BICUBIC
         || this.mode == PurescaleConfig.UpscaleMode.NIS_STYLE;
   }

   public boolean usesDynamicFrameGen() {
      return this.fgFactor >= 2 && this.autoFgEngaged;
   }

   public int frameGenFactor() {
      int f = this.usesDynamicFrameGen() ? Math.max(2, Math.min(4, this.dynamicFgFactor)) : Math.max(1, this.fgFactor);
      return Math.max(1, Math.min(f, this.fgFactorCeiling));
   }

   public int frameGenGenerated() {
      return Math.max(0, this.frameGenFactor() - 1);
   }

   public boolean isReprojectionCapable() {
      return this.fgEngine == PurescaleConfig.FgEngine.REPROJECTION
         || this.fgEngine == PurescaleConfig.FgEngine.ADAPTIVE
         || this.fgEngine == PurescaleConfig.FgEngine.SMART
         || this.fgEngine == PurescaleConfig.FgEngine.HYBRID;
   }

   public boolean isActive() {
      if (!this.enabled || this.peekNative || this.benchmarkActive || this.mode == PurescaleConfig.UpscaleMode.OFF) {
         return false;
      } else if (this.isVendorUpscaler()) {
         return Accord.vendeurPret(this.mode);
      } else if (!this.isNativePostMode() && !this.isNativeAa()) {
         float s = this.effectiveRenderScale();
         return s < 0.999F || s > 1.001F;
      } else {
         return true;
      }
   }

   /** Tout ce qui vient du fichier est ramené à une valeur permise. */
   public PurescaleConfig normaliser() {
      if (this.mode != PurescaleConfig.UpscaleMode.DLSS && this.mode != PurescaleConfig.UpscaleMode.FSR41 && this.mode != PurescaleConfig.UpscaleMode.FSR1) {
         this.mode = PurescaleConfig.UpscaleMode.XAIS2_ULTRA;
      }

      if (this.quality != PurescaleConfig.Quality.NATIVE_AA
         && this.quality != PurescaleConfig.Quality.BALANCED
         && this.quality != PurescaleConfig.Quality.PERFORMANCE
         && this.quality != PurescaleConfig.Quality.ULTRA_PERFORMANCE
         && (this.quality != PurescaleConfig.Quality.DYNAMIC || this.isVendorUpscaler())) {
         this.quality = PurescaleConfig.Quality.QUALITY;
      }

      if (this.targetFps == null) {
         this.targetFps = PurescaleConfig.TargetFps.FPS60;
      }

      if (this.fgEngine != PurescaleConfig.FgEngine.DLSS_FG) {
         this.fgEngine = PurescaleConfig.FgEngine.INTERPOLATION;
      }

      this.fgFactor = Math.clamp(this.fgFactor, 1, 4);
      this.sharpness = Float.isFinite(this.sharpness) ? Math.clamp(this.sharpness, 0.0F, 1.0F) : 0.5F;
      return this;
   }

   /** Null si le texte n'est pas un réglage lisible. */
   public static PurescaleConfig lire(Reader texte) {
      try {
         PurescaleConfig c = GSON.fromJson(texte, PurescaleConfig.class);
         return c == null ? null : c.normaliser();
      } catch (RuntimeException e) {
         return null;
      }
   }

   public static PurescaleConfig load() {
      Path path = configPath();
      if (Files.exists(path)) {
         try (Reader r = Files.newBufferedReader(path)) {
            PurescaleConfig c = lire(r);
            if (c != null) {
               return c;
            }
         } catch (IOException e) {
            Purescale.LOGGER.warn("[SC Upscaler] réglages illisibles", e);
         }

         Purescale.LOGGER.warn("[SC Upscaler] réglages illisibles : le mod démarre désactivé, le fichier est gardé jusqu'au prochain changement");
      }

      return new PurescaleConfig();
   }

   private static Path configPath() {
      return FabricLoader.getInstance().getConfigDir().resolve("sc-upscaler.json");
   }

   public static PurescaleConfig get() {
      if (instance == null) {
         instance = load();
      }

      return instance;
   }

   public void save() {
      Path path = configPath();

      try {
         Files.createDirectories(path.getParent());

         try (Writer writer = Files.newBufferedWriter(path)) {
            GSON.toJson(this, writer);
         }
      } catch (IOException e) {
         Purescale.LOGGER.warn("[SC Upscaler] Failed to write config", e);
      }
   }

   public enum FgEngine {
      DLSS_FG,
      INTERPOLATION,
      OPTICAL_FLOW,
      REPROJECTION,
      ADAPTIVE,
      SMART,
      HYBRID,
      FLUID,
      CINEMATIC;
   }

   public enum FgReprojectQuality {
      STANDARD,
      BALANCED,
      QUALITY;
   }

   public enum FrameGen {
      OFF(1),
      X2(2),
      X3(3),
      X4(4),
      X5(5);

      public final int factor;

      FrameGen(int factor) {
         this.factor = factor;
      }

      public int generatedFrames() {
         return this.factor - 1;
      }
   }

   public enum Quality {
      SSAA_2X(2.0F),
      SSAA_15X(1.5F),
      SSAA_125X(1.25F),
      NATIVE_AA(1.0F),
      MAX_QUALITY(0.87F),
      ULTRA_QUALITY(0.77F),
      QUALITY(0.667F),
      BALANCED(0.59F),
      PERFORMANCE(0.5F),
      ULTRA_PERFORMANCE(0.33F),
      DYNAMIC(Float.NaN),
      CUSTOM(Float.NaN);

      public final float scale;

      Quality(float scale) {
         this.scale = scale;
      }
   }

   public enum TargetFps {
      FPS30(30),
      FPS45(45),
      FPS60(60),
      FPS90(90),
      FPS120(120),
      FPS144(144);

      public final int value;

      TargetFps(int value) {
         this.value = value;
      }
   }

   public enum UpscaleMode {
      OFF,
      NEAREST,
      BILINEAR,
      BICUBIC,
      NIS_STYLE,
      DLSS,
      FSR41,
      FSR1,
      FSR3,
      XAIS1,
      XAIS2_ULTRA,
      XESS,
      DLAA,
      SHARPEN;
   }
}
