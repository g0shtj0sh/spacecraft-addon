package com.spacecraftmobs.client;

import com.geckolib.constant.DataTickets;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.spacecraftmobs.SpaceCraftMobs;
import com.spacecraftmobs.ToxicGlob;
import com.spacecraftmobs.client.fast.FastBone;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Crachat et bombe : le modèle regarde là où il va. */
public class ToxicGlobRenderer<R extends EntityRenderState & GeoRenderState> extends GeoEntityRenderer<ToxicGlob, R> {
	public ToxicGlobRenderer(EntityRendererProvider.Context context, String name) {
		super(context, new SpaceMobModel<>(SpaceCraftMobs.id(name)));
		withRenderLayer(new GlowLayer<>(this));
	}

	@Override
	public void submitRenderTasks(RenderPassInfo<R> info, OrderedSubmitNodeCollector renderTasks, @Nullable RenderType renderType) {
		if (renderType != null)
			SpaceMobRenderer.submitModel(info, renderTasks, renderType, ShadowPass.active() ? FastBone.Mode.SHADOW : FastBone.Mode.MAIN, info.packedLight());
	}

	/** Un projectile de Minecraft tourne à l'envers d'une créature : son +Z suit sa course. */
	@Override
	protected void applyRotations(RenderPassInfo<R> info, PoseStack poseStack, float nativeScale) {
		float middle = info.renderState().boundingBoxHeight / 2;
		float yaw = info.renderState().getOrDefaultGeckolibData(DataTickets.ENTITY_YAW, 0f), pitch = info.renderState().getOrDefaultGeckolibData(DataTickets.ENTITY_PITCH, 0f);
		poseStack.translate(0, middle, 0);
		poseStack.mulPose(Axis.YP.rotationDegrees(yaw + 180f));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
		poseStack.translate(0, -middle, 0);
	}

	@Override
	protected AABB getBoundingBoxForCulling(ToxicGlob glob) {
		return glob.getBoundingBox().inflate(1);
	}
}
