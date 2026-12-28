package fr.spacetractor.client;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.Optional;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Comment se dessinent les ondes : posées sur le décor, des deux côtés, sans jamais cacher ce qui est derrière. */
final class BeamLight {
	private static final RenderPipeline WAVES = pipeline("beam", BlendFunction.TRANSLUCENT);
	static final RenderType TYPE = RenderType.create("spacetractor_beam", RenderSetup.builder(WAVES).createRenderSetup());

	private BeamLight() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("spacetractor", path);
	}

	private static RenderPipeline pipeline(String name, BlendFunction blend) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
			.withLocation(id("pipeline/" + name))
			.withVertexShader("core/rendertype_lightning")
			.withFragmentShader("core/rendertype_lightning")
			.withColorTargetState(new ColorTargetState(blend))
			.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withDepthStencilState(Optional.of(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)))
			.withCull(false)
			.build();
	}

	static void init() {
		RenderPipelines.register(WAVES);
	}
}
