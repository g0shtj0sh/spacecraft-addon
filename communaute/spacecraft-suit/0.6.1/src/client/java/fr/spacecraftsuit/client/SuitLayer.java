package fr.spacecraftsuit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

final class SuitLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	SuitLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		SuitRender.State suit = state.getData(SuitRender.KEY);
		if (suit != null) {
			poseStack.pushPose();
			getParentModel().root().translateAndRotate(poseStack);
			SuitRender.submitAll(SuitBones.of(getParentModel()), suit, poseStack, collector, light, LivingEntityRenderer.getOverlayCoords(state, 0.0F));
			poseStack.popPose();
		}
	}
}
