package fr.spacedeco.client;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Les façons de dessiner sur le voile, des deux côtés à la fois et sans jamais cacher ce qui est derrière (pas d'écriture de profondeur). */
final class FieldLight {
	private static final RenderPipeline LIGHT = pipeline("field_light", BlendFunction.LIGHTNING);
	private static final RenderPipeline SCRAMBLE = pipeline("field_static", BlendFunction.TRANSLUCENT);
	private static final RenderPipeline VEIL = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
		.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
		.withLocation(id("pipeline/field_veil"))
		.withVertexShader("core/position_tex_color")
		.withFragmentShader("core/position_tex_color")
		.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
		.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
		.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
		.withPrimitiveTopology(PrimitiveTopology.QUADS)
		.withDepthStencilState(Optional.of(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)))
		.withCull(false)
		.build();
	/** Lumière qui s'ajoute au décor. */
	static final RenderType TYPE = RenderType.create("spacedeco_field_light", RenderSetup.builder(LIGHT).createRenderSetup());
	/** Cases du brouillage, qui peuvent aussi assombrir. */
	static final RenderType STATIC = RenderType.create("spacedeco_field_static", RenderSetup.builder(SCRAMBLE).createRenderSetup());
	/** Le reflet du voile au repos : une image qui se répète tous les 16 blocs. */
	static final RenderType REST = RenderType.create("spacedeco_field_veil",
		RenderSetup.builder(VEIL).withTexture("Sampler0", id("textures/effect/veil.png")).createRenderSetup());

	private FieldLight() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("spacedeco", path);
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
		RenderPipelines.register(LIGHT);
		RenderPipelines.register(SCRAMBLE);
		RenderPipelines.register(VEIL);
	}
}
