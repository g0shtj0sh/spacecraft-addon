package fr.spaceshield.client;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/** Des carrés texturés dans le repère d'un vaisseau, gardés d'une image à l'autre pour ne rien allouer. */
final class ShieldMesh {
	private static final RenderPipeline SHELL_PIPELINE = pipeline("shield_shell", new ColorTargetState(BlendFunction.TRANSLUCENT), false, false);
	private static final RenderPipeline CORE_PIPELINE = pipeline("shield_core", ColorTargetState.DEFAULT, true, false);
	private static final RenderPipeline GHOST_PIPELINE = pipeline("cloak_ghost", new ColorTargetState(BlendFunction.TRANSLUCENT), false, true);
	/** La coque : transparente, vue des deux côtés, sans jamais cacher ce qui est derrière. */
	static final RenderType SHELL = type("shield_shell", SHELL_PIPELINE, "textures/effect/shield.png");
	/** Le cœur des générateurs : plein et toujours lumineux. */
	static final RenderType CORE = type("shield_core", CORE_PIPELINE, "textures/effect/cores.png");
	/** Un vaisseau camouflé vu par son équipage : ses propres textures, presque transparentes. */
	static final RenderType GHOST = RenderType.create("spaceshield_cloak_ghost",
		RenderSetup.builder(GHOST_PIPELINE).withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS).createRenderSetup());
	/** Le bord brillant de la vague : des carrés d'une seule couleur. */
	static final RenderType GLOW = type("cloak_glow", SHELL_PIPELINE, "textures/effect/cores.png");
	/** La taille de cores.png, une seule image pour tout ce qui s'anime dans les deux générateurs, et un de ses pixels blancs. */
	static final float CORES_W = 64, CORES_H = 20, WHITE_U = 40.5F / CORES_W, WHITE_V = 18.5F / CORES_H;

	/** Cinq nombres par sommet (place depuis la caméra, puis image) et sa couleur. */
	private float[] points = new float[256 * 20];
	private int[] colors = new int[1024];
	private int vertices;

	static void init() {
		RenderPipelines.register(SHELL_PIPELINE);
		RenderPipelines.register(CORE_PIPELINE);
		RenderPipelines.register(GHOST_PIPELINE);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("spaceshield", path);
	}

	private static RenderPipeline pipeline(String name, ColorTargetState target, boolean depth, boolean cull) {
		return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
			.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
			.withLocation(id("pipeline/" + name))
			.withVertexShader("core/position_tex_color")
			.withFragmentShader("core/position_tex_color")
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
			.withColorTargetState(target)
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withDepthStencilState(Optional.of(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), depth)))
			.withCull(cull)
			.build();
	}

	private static RenderType type(String name, RenderPipeline pipeline, String texture) {
		return RenderType.create("spaceshield_" + name, RenderSetup.builder(pipeline).withTexture("Sampler0", id(texture)).createRenderSetup());
	}

	void clear() {
		vertices = 0;
	}

	boolean isEmpty() {
		return vertices == 0;
	}

	/** Un sommet, depuis la caméra ; quatre à la suite font un carré. */
	void vertex(float x, float y, float z, float u, float v, int color) {
		if (vertices == colors.length) {
			colors = Arrays.copyOf(colors, vertices * 2);
			points = Arrays.copyOf(points, vertices * 10);
		}
		int n = vertices * 5;
		points[n] = x;
		points[n + 1] = y;
		points[n + 2] = z;
		points[n + 3] = u;
		points[n + 4] = v;
		colors[vertices++] = color;
	}

	void emit(PoseStack.Pose pose, VertexConsumer buffer) {
		long start = fr.spaceshield.Meter.start();
		for (int i = 0, n = 0; i < vertices; i++, n += 5) {
			buffer.addVertex(pose, points[n], points[n + 1], points[n + 2]).setUv(points[n + 3], points[n + 4]).setColor(colors[i]);
		}
		fr.spaceshield.Meter.stop("sommets", start);
	}
}
