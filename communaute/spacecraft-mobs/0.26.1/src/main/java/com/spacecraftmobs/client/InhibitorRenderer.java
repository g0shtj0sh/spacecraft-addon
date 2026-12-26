package com.spacecraftmobs.client;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.GeoBlockRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraftmobs.InhibitorBlockEntity;
import com.spacecraftmobs.SpaceCraftMobs;
import com.spacecraftmobs.client.fast.FastBone;
import com.spacecraftmobs.client.fast.FastModel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Inhibiteur : passe de la texture éteinte à l'allumée en fondu, avec les cristaux et l'anneau qui brillent dans le noir. */
public final class InhibitorRenderer<R extends BlockEntityRenderState & GeoRenderState> extends GeoBlockRenderer<InhibitorBlockEntity, R> {
	private static final Identifier OFF = SpaceCraftMobs.id("textures/entity/inhibiteur.png"), ON = SpaceCraftMobs.id("textures/entity/inhibiteur_actif.png"),
			GLOW = SpaceCraftMobs.id("textures/entity/inhibiteur_glowmask.png");
	private static final DataTicket<Float> SPIN = DataTicket.create("spacecraft_mobs_rotation", Float.class), LIGHT = DataTicket.create("spacecraft_mobs_lumiere", Float.class);

	/** Le dernier créé, repris pour les inhibiteurs à bord des vaisseaux. */
	public static @Nullable InhibitorRenderer<?> current;

	public InhibitorRenderer(BlockEntityRendererProvider.Context context) {
		super(context, new SpaceMobModel<>(SpaceCraftMobs.id("inhibiteur")));
		withRenderLayer(new Light<>(this));
		current = this;
	}

	@Override
	public void extractRenderState(InhibitorBlockEntity block, R state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		block.advance((block.getLevel().getGameTime() + partialTick) / 20.0);
		super.extractRenderState(block, state, partialTick, camera, breaking);
		state.addGeckolibData(SPIN, block.spin());
		state.addGeckolibData(LIGHT, block.glow());
	}

	/** En construction, c'est le modèle du bloc qu'on voit. */
	@Override
	public boolean shouldRender(InhibitorBlockEntity block, Vec3 camera) {
		return block.working() && super.shouldRender(block, camera);
	}

	/** À bord : le bloc n'existe pas dans le monde, sa lumière est celle de son morceau de vaisseau. */
	public BlockEntityRenderState extract(InhibitorBlockEntity block, float partialTick, int light) {
		R state = createRenderState();
		extractRenderState(block, state, partialTick, Vec3.ZERO, null);
		state.lightCoords = light;
		return state;
	}

	@SuppressWarnings("unchecked")
	public void submitAboard(BlockEntityRenderState state, PoseStack poseStack, SubmitNodeCollector tasks) {
		submit((R)state, poseStack, tasks, new CameraRenderState());
	}

	@Override
	public void adjustModelBonesForRender(RenderPassInfo<R> info, BoneSnapshots snapshots) {
		super.adjustModelBonesForRender(info, snapshots);
		float spin = info.getOrDefaultGeckolibData(SPIN, 0f);
		snapshots.ifPresent("cristal", bone -> bone.setRotY((float)Math.toRadians(spin)));
	}

	@Override
	public void submitRenderTasks(RenderPassInfo<R> info, OrderedSubmitNodeCollector tasks, @Nullable RenderType type) {
		float light = info.getOrDefaultGeckolibData(LIGHT, 0f);
		int packed = info.renderState().lightCoords;
		draw(info, tasks, RenderTypes.entityCutout(light >= 1 ? ON : OFF), ShadowPass.active() ? FastBone.Mode.SHADOW : FastBone.Mode.MAIN, packed, -1);
	}

	/** La texture allumée en fondu, puis ce qui brille ; jamais dans les ombres. */
	private static final class Light<R extends BlockEntityRenderState & GeoRenderState> extends GeoRenderLayer<InhibitorBlockEntity, Void, R> {
		Light(GeoRenderer<InhibitorBlockEntity, Void, R> renderer) {
			super(renderer);
		}

		@Override
		public void submitRenderTask(RenderPassInfo<R> info, SubmitNodeCollector tasks) {
			float light = info.getOrDefaultGeckolibData(LIGHT, 0f);

			if (light <= 0 || ShadowPass.active() || !info.willRender())
				return;

			int level = Math.round(255 * light);

			if (light < 1)
				draw(info, tasks.order(1), RenderTypes.entityTranslucent(ON), FastBone.Mode.MAIN, info.renderState().lightCoords, level << 24 | 0xFFFFFF);

			draw(info, tasks.order(2), RenderTypes.eyes(GLOW), FastBone.Mode.GLOW, 0xF000F0, level * 0x01010101);
		}
	}

	private static <S extends GeoRenderState> void draw(RenderPassInfo<S> info, OrderedSubmitNodeCollector tasks, RenderType type, FastBone.Mode mode, int light, int color) {
		int overlay = info.packedOverlay();

		tasks.submitCustomGeometry(info.poseStack(), type, (pose, consumer) -> {
			PoseStack poseStack = info.poseStack();
			poseStack.pushPose();
			poseStack.last().set(pose);
			info.renderPosed(() -> {
				if (info.model() instanceof FastModel model)
					model.render(mode, info, consumer, light, overlay, color);
				else
					info.model().render(info, consumer, light, overlay, color);
			});
			poseStack.popPose();
		});
	}
}
