package fr.scaddons.upscaler.moteur;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.shaders.UniformType;
import java.util.Optional;
import net.minecraft.resources.Identifier;

public final class PurescaleShaders {
   private static final Identifier SCREENQUAD = Purescale.id("core/screenquad");
   private static final String[] FSR = new String[]{"InSampler"};
   private static final String[] INTERP_S = new String[]{"ColorA", "ColorB", "DepthB", "DepthA"};
   private static final String[] COMPARE_S = new String[]{"Pipeline", "Source"};
   private static final String[] MVEC_S = new String[]{"InDepth", "ObjMotion"};
   private static final String[] UIALPHA_S = new String[]{"Final", "Hudless"};
   public static final RenderPipeline EASU = make(
      Purescale.id("pipeline/fsr_easu"), Purescale.id("core/purescale_easu"), FSR, "FsrConfig", PurescaleShaders.Fmt.RGBA8
   );
   public static final RenderPipeline COMPARE = make(
      Purescale.id("pipeline/compare"), Purescale.id("core/purescale_compare"), COMPARE_S, "CmpConfig", PurescaleShaders.Fmt.RGBA8
   );
   public static final RenderPipeline BFI = make(Purescale.id("pipeline/bfi"), Purescale.id("core/purescale_bfi"), FSR, "FsrConfig", PurescaleShaders.Fmt.RGBA8);
   public static final RenderPipeline FG_CLEAN = make(
      Purescale.id("pipeline/fg_clean"), Purescale.id("core/purescale_fg_clean"), FSR, "FsrConfig", PurescaleShaders.Fmt.RGBA8
   );
   public static final RenderPipeline UI_ALPHA = make(
      Purescale.id("pipeline/ui_alpha"), Purescale.id("core/purescale_ui_alpha"), UIALPHA_S, null, PurescaleShaders.Fmt.RGBA8
   );
   public static final RenderPipeline MVEC = make(
      Purescale.id("pipeline/mvec"), Purescale.id("core/purescale_mvec"), MVEC_S, "MvecConfig", PurescaleShaders.Fmt.RG16F
   );
   public static final RenderPipeline DEPTH_COPY = make(
      Purescale.id("pipeline/depth_copy"), Purescale.id("core/purescale_depth_copy"), FSR, "FsrConfig", PurescaleShaders.Fmt.R32F
   );
   public static final RenderPipeline RCAS = make(
      Purescale.id("pipeline/fsr_rcas"), Purescale.id("core/purescale_rcas"), FSR, "FsrConfig", PurescaleShaders.Fmt.RGBA8
   );
   public static final RenderPipeline INTERP = make(
      Purescale.id("pipeline/frame_interp"), Purescale.id("core/purescale_interp"), INTERP_S, "InterpConfig", PurescaleShaders.Fmt.RGBA8
   );
   public static final RenderPipeline INTERP_FLOW = make(
      Purescale.id("pipeline/frame_interp_flow"), Purescale.id("core/purescale_interp_flow"), INTERP_S, "InterpConfig", PurescaleShaders.Fmt.RGBA8
   );

   public static final RenderPipeline MEMOIRE = make(
      Purescale.id("pipeline/memoire"),
      Purescale.id("core/memoire"),
      new String[]{"Image", "Profondeur", "ObjMotion", "Memoire"},
      "MemoireConfig",
      PurescaleShaders.Fmt.RGBA8
   );

   /** Mouvement propre des vaisseaux et des entités : xy = mouvement, w = 1 là où un objet couvre le pixel. */
   public static final RenderPipeline OBJETS = RenderPipeline.builder()
      .withLocation(Purescale.id("pipeline/mouvement"))
      .withVertexShader(Purescale.id("core/mouvement"))
      .withFragmentShader(Purescale.id("core/mouvement"))
      .withBindGroupLayout(
         BindGroupLayout.builder()
            .withSampler("InDepth")
            .withUniform("Mouvement", UniformType.UNIFORM_BUFFER)
            .withUniform("Cases", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
            .build()
      )
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_FLOAT, 15))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withCull(false)
      .build();

   private PurescaleShaders() {
   }

   private static RenderPipeline make(Identifier location, Identifier fragment, String[] samplers, String uniform, PurescaleShaders.Fmt fmt) {
      Builder b = RenderPipeline.builder().withLocation(location).withVertexShader(SCREENQUAD).withFragmentShader(fragment);
      com.mojang.blaze3d.pipeline.BindGroupLayout.Builder bg = BindGroupLayout.builder();

      for (String s : samplers) {
         bg.withSampler(s);
      }

      if (uniform != null) {
         bg.withUniform(uniform, UniformType.UNIFORM_BUFFER);
      }

      b = b.withBindGroupLayout(bg.build()).withColorTargetState(colorState(fmt)).withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
      return b.withCull(false).build();
   }

   private static ColorTargetState colorState(PurescaleShaders.Fmt fmt) {
      return switch (fmt) {
         case RGBA8 -> ColorTargetState.DEFAULT;
         case RG16F -> new ColorTargetState(Optional.empty(), GpuFormat.RG16_FLOAT, 15);
         case R32F -> new ColorTargetState(Optional.empty(), GpuFormat.R32_FLOAT, 15);
      };
   }


   private enum Fmt {
      RGBA8,
      RG16F,
      R32F;
   }
}
