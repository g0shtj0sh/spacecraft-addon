package fr.scaddons.creatif.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccessor {
    @Accessor("MATRICES_FOG_SNIPPET") static RenderPipeline.Snippet sca$repere() { throw new AssertionError(); }
    @Invoker("register") static RenderPipeline sca$inscrire(RenderPipeline p) { throw new AssertionError(); }
}
