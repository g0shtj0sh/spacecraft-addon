package fr.spacecraftsuit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.spacecraftsuit.SuitLook;
import fr.spacecraftsuit.SuitStandBlock;
import fr.spacecraftsuit.SuitStandBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class SuitStandRenderer implements BlockEntityRenderer<SuitStandBlockEntity, SuitStandRenderer.State> {
	static final class State extends BlockEntityRenderState {
		private @Nullable SuitLook look;
		private float yaw;
	}

	SuitStandRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		SuitStandBlockEntity stand, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking
	) {
		BlockEntityRenderer.super.extractRenderState(stand, state, partialTicks, camera, breaking);
		state.look = stand.look();
		state.yaw = stand.getBlockState().getValue(SuitStandBlock.FACING).toYRot();
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.look == null) {
			return;
		}
		poseStack.pushPose();
		// Mêmes transformations qu'un joueur debout, posé sur le socle.
		poseStack.translate(0.5F, 0.125F, 0.5F);
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - state.yaw));
		poseStack.scale(-0.9375F, -0.9375F, 0.9375F);
		poseStack.translate(0.0F, -1.501F, 0.0F);
		SuitRender.submitMannequin(SuitBones.STANDING, poseStack, collector, state.lightCoords);
		SuitRender.submitAll(SuitBones.STANDING, SuitRender.State.still(state.look), poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY);
		poseStack.popPose();
	}

	/** Le scaphandre dépasse du bloc : sans cela il disparaîtrait quand on ne voit que son buste. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}
}
