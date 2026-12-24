package fr.spacebounty.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.spacebounty.SpaceBounty;
import fr.spacebounty.client.mixin.PipelinesAccessor;
import fr.spacebounty.client.mixin.RenderTypeInvoker;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** La matière des hologrammes : le skin transformé en lumière bleue, rouge ou ambre. */
enum Holo {
	BLUE, LOST, AMBER;

	private static final @Nullable MethodHandle SHADERS = iris();
	private final Map<Identifier, RenderType> types = new HashMap<>();
	private @Nullable RenderPipeline pipeline;

	RenderType of(Identifier skin) {
		// Un pack de shaders remplace les rendus du jeu : on prend alors une matière qu'il connaît.
		if (shaders()) {
			return RenderTypes.entityTranslucentEmissive(skin);
		}
		if (pipeline == null) {
			pipeline = RenderPipeline.builder(PipelinesAccessor.spacebounty$entity())
				.withLocation(SpaceBounty.id("pipeline/hologram_" + name().toLowerCase(java.util.Locale.ROOT)))
				.withVertexShader(SpaceBounty.id("core/hologram")).withFragmentShader(SpaceBounty.id("core/hologram")).withShaderDefine(name())
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withCull(true).build();
		}
		return types.computeIfAbsent(skin, id -> RenderTypeInvoker.spacebounty$create("spacebounty_hologram",
			RenderSetup.builder(pipeline).withTexture("Sampler0", id).sortOnUpload().createRenderSetup()));
	}

	/** Teinte de secours quand un pack de shaders est actif. */
	int tint(int alpha) {
		return alpha << 24 | (!shaders() ? 0xFFFFFF : this == BLUE ? 0x6ABCFF : this == LOST ? 0xFF7A66 : 0xFFC040);
	}

	private static boolean shaders() {
		try {
			return SHADERS != null && (boolean) SHADERS.invoke();
		} catch (Throwable e) {
			return false;
		}
	}

	private static @Nullable MethodHandle iris() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) {
			return null;
		}
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			var lookup = MethodHandles.publicLookup();
			Object instance = lookup.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
			return lookup.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
		} catch (Throwable e) {
			return null;
		}
	}
}
