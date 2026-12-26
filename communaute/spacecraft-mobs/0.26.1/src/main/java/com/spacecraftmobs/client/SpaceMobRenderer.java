package com.spacecraftmobs.client;

import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.constant.dataticket.DataTicket;
import com.mojang.math.Axis;
import com.spacecraftmobs.Beant;
import com.spacecraftmobs.HullDweller;
import com.spacecraftmobs.client.compat.HullFollower;
import com.spacecraftmobs.MobKind;
import com.spacecraftmobs.SpaceCraftMobs;
import com.spacecraftmobs.Maxi;
import com.spacecraftmobs.Pallastre;
import com.spacecraftmobs.SpaceMob;
import com.spacecraftmobs.ToxicPuddle;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraftmobs.client.fast.FastBone;
import com.spacecraftmobs.client.fast.FastModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class SpaceMobRenderer<R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<SpaceMob, R> {
	public SpaceMobRenderer(EntityRendererProvider.Context context, MobKind kind) {
		super(context, new SpaceMobModel<>(SpaceCraftMobs.id(kind.id())));
		withRenderLayer(new GlowLayer<>(this));
	}

	/** Nombre d'affichages demandés, lu par {@link MobsBench} pour vérifier que les mobs sont vraiment dessinés. */
	static int submitted;

	@Override
	public void submit(R renderState, PoseStack poseStack, SubmitNodeCollector renderTasks, CameraRenderState cameraState) {
		submitted++;
		super.submit(renderState, poseStack, renderTasks, cameraState);
	}

	@Override
	public void submitRenderTasks(RenderPassInfo<R> info, OrderedSubmitNodeCollector renderTasks, @Nullable RenderType renderType) {
		if (renderType != null)
			submitModel(info, renderTasks, renderType, ShadowPass.active() ? FastBone.Mode.SHADOW : FastBone.Mode.MAIN, info.packedLight());
	}

	/** Même chose que GeckoLib, avec le choix de ce qu'on dessine. */
	static <S extends GeoRenderState> void submitModel(RenderPassInfo<S> info, OrderedSubmitNodeCollector renderTasks, RenderType renderType, FastBone.Mode mode, int light) {
		int overlay = info.packedOverlay(), color = info.renderColor();

		renderTasks.submitCustomGeometry(info.poseStack(), renderType, (pose, consumer) -> {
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

	private static final DataTicket<HullFollower.View> VIEW = DataTicket.create("spacecraft_mobs_coque", HullFollower.View.class);
	private static final DataTicket<Float> GAZE = DataTicket.create("spacecraft_mobs_fixe", Float.class);
	private static final DataTicket<Float> PITCH = DataTicket.create("spacecraft_mobs_tangage", Float.class);

	/** Maxi : tangage de tout le corps, courbure par anneau, et hauteur du centre du corps dans le modèle. */
	private record Body(float pitch, float bendYaw, float bendPitch, float center, float[] front, float[] rear) {}

	/** Articulations du corps, en blocs devant son milieu à la taille normale. */
	private static final double[] FRONT_JOINTS = {0, 6.5, 13, 19.5, 26, 32.5, 39, 49}, REAR_JOINTS = {-6.5, -13, -19.5, -25.5, -31.5, -37, -42.5, -47.5, -52.5, -57, -61.5, -65.5};

	private static final DataTicket<Body> BODY = DataTicket.create("spacecraft_mobs_corps", Body.class);
	private static final String[] FRONT = {"cou6", "cou5", "cou4", "cou3", "cou2", "cou1", "head_ai"}, REAR = {"queue1", "queue2", "queue3", "queue4", "queue5", "queue6", "queue7", "queue8", "queue9", "queue10", "queue11"};

	private static final DataTicket<Long> TILES = DataTicket.create("spacecraft_mobs_dalles", Long.class);
	private static final DataTicket<Float> LOOK = DataTicket.create("spacecraft_mobs_regard", Float.class);

	/** Flaque : une dalle par bloc, cachée au-dessus du vide et décalée sur une marche. Pallastre : la tête suit la hauteur de sa cible. */
	@Override
	public void adjustModelBonesForRender(RenderPassInfo<R> info, BoneSnapshots snapshots) {
		super.adjustModelBonesForRender(info, snapshots);
		Long tiles = info.renderState().getGeckolibData(TILES);
		Float look = info.renderState().getGeckolibData(LOOK);

		if (look != null)
			snapshots.ifPresent("head_ai", bone -> bone.setRotX((float)Math.toRadians(-look)));

		Body body = info.renderState().getGeckolibData(BODY);

		// Virage : l'avant est déjà tourné plus loin, l'arrière est encore sur l'ancien cap.
		// Relief : chaque anneau prend la pente du sol sous lui.
		if (body != null) {
			for (int i = 0; i < FRONT.length; i++) {
				float slope = body.front()[i];
				snapshots.ifPresent(FRONT[i], bone -> bone.setRotX(bone.getRotX() + body.bendPitch() + slope).setRotY(bone.getRotY() - body.bendYaw()));
			}

			for (int i = 0; i < REAR.length; i++) {
				float slope = body.rear()[i];
				snapshots.ifPresent(REAR[i], bone -> bone.setRotX(bone.getRotX() - body.bendPitch() * 0.8f + slope).setRotY(bone.getRotY() + body.bendYaw() * 0.8f));
			}
		}

		if (tiles == null)
			return;

		for (int tile = 0; tile < 25; tile++) {
			int step = ToxicPuddle.step(tiles, tile), row = tile / 5, column = tile % 5;

			snapshots.ifPresent(ToxicPuddle.TILE_BONES[tile], bone -> {
				bone.skipRender(step == ToxicPuddle.NONE);

				// En l'air, les bulles restent ; au sol, elles partent avec leur dalle.
				if (step == ToxicPuddle.NONE)
					bone.skipChildrenRender(tiles != ToxicPuddle.CLOUD);
				else
					bone.setTranslateY(step * 16f);
			});

			if (tiles == ToxicPuddle.CLOUD && row > 0 && row < 4 && column > 0 && column < 4)
				snapshots.ifPresent("reflet_" + row + "_" + column, bone -> bone.skipRender(true));
		}
	}

	/** Mangeur de coque : place et orientation lues sur le vaisseau tel qu'il est dessiné à cette image. */
	@Override
	public void extractRenderState(SpaceMob mob, R state, float partialTick) {
		super.extractRenderState(mob, state, partialTick);

		// Le Béant fixe celui qui le regarde, où qu'il aille ; son trou noir reste derrière lui.
		if (mob instanceof Beant || mob instanceof Beant.BlackHole hole && hole.follows()) {
			double eye = Beant.EYE * mob.getScale();
			float[] gaze = Beant.towards(new Vec3(state.x, state.y + eye, state.z), Minecraft.getInstance().gameRenderer.mainCamera().position());
			state.bodyRot = gaze[0];
			state.yRot = state.xRot = 0;
			state.addGeckolibData(GAZE, gaze[1]);
		}

		if (mob instanceof ToxicPuddle puddle)
			state.addGeckolibData(TILES, puddle.tiles());
		else if (mob instanceof Maxi maxi) {
			float torso = maxi.slope(0, -6.5, partialTick);
			state.addGeckolibData(BODY, new Body(maxi.getXRot(partialTick) - (float)Math.toDegrees(torso), maxi.bendYaw(partialTick), maxi.bendPitch(partialTick), maxi.act().grounded() ? 2.3f : 3.75f,
					maxi.drape(FRONT_JOINTS, torso, partialTick), maxi.drape(REAR_JOINTS, torso, partialTick)));
		}
		else if (mob instanceof Pallastre)
			state.addGeckolibData(LOOK, mob.getXRot(partialTick));

		if (!(mob instanceof HullDweller dweller))
			return;

		HullFollower.View view = HullFollower.view(dweller, partialTick);
		state.addGeckolibData(VIEW, view);
		state.addGeckolibData(PITCH, view == null ? dweller.getXRot(partialTick) : 0f);

		if (view != null) {
			state.x = view.position().x;
			state.y = view.position().y;
			state.z = view.position().z;
			state.shadowPieces.clear();
		}
	}

	@Override
	protected void applyRotations(RenderPassInfo<R> info, PoseStack poseStack, float nativeScale) {
		HullFollower.View view = info.renderState().getGeckolibData(VIEW);

		if (view != null) {
			poseStack.mulPose(view.rotation());
			poseStack.translate(view.shift().x, view.shift().y, view.shift().z);
			return;
		}

		super.applyRotations(info, poseStack, nativeScale);
		Body body = info.renderState().getGeckolibData(BODY);

		if (body != null)
			poseStack.rotateAround(Axis.XP.rotationDegrees(-body.pitch()), 0, body.center(), 0);

		Float gaze = info.renderState().getGeckolibData(GAZE);

		if (gaze != null)
			poseStack.rotateAround(Axis.XP.rotationDegrees(-gaze), 0, (float)Beant.EYE, 0);

		Float pitch = info.renderState().getGeckolibData(PITCH);

		if (pitch != null && pitch != 0)
			poseStack.rotateAround(Axis.XP.rotationDegrees(-pitch), 0, 0.35f, 0);
	}

	@Override
	protected float getDeathMaxRotation(GeoRenderState state) {
		return 0;
	}

	/** Pendant la fermeture, dessinés même hors de l'écran : sinon l'animation ne partirait que quand on se retourne. */
	@Override
	protected boolean affectedByCulling(SpaceMob mob) {
		return !(mob instanceof Beant beant && beant.leaving() || mob instanceof Beant.BlackHole hole && hole.follows());
	}

	/** Boîte à la taille réelle du modèle : il ne disparaît pas quand son centre sort de l'écran. */
	@Override
	protected AABB getBoundingBoxForCulling(SpaceMob mob) {
		return AABB.ofSize(mob.position(), 0, 0, 0).inflate(mob.kind().reach() * mob.getScale());
	}
}
