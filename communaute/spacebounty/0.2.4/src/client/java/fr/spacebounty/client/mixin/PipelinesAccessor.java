package fr.spacebounty.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderPipelines.class)
public interface PipelinesAccessor {
	@Accessor("ENTITY_EMISSIVE_SNIPPET")
	static RenderPipeline.Snippet spacebounty$entity() {
		throw new AssertionError();
	}
}
