package fr.spacedeco.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Pour placer un modèle exactement comme le jeu le dessine. */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererInvoker {
	@Invoker("setupRotations")
	void spacedeco$setupRotations(LivingEntityRenderState state, PoseStack pose, float bodyRot, float scale);

	@Invoker("scale")
	void spacedeco$scale(LivingEntityRenderState state, PoseStack pose);
}
