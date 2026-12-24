package fr.spacemenu.space;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Dessine les planètes carrées et le joueur dans une image de la taille de l'écran. */
public final class SpaceSceneRenderer extends PictureInPictureRenderer<SpaceSceneState> {
	private static final RenderType FLAT = RenderTypes.entityTranslucentEmissive(SpaceScene.WHITE);
	/** Coques lumineuses autour de chaque planète : taille et opacité. */
	private static final float[][] SHELLS = {{1.07F, 0.20F}, {1.17F, 0.09F}};
	private static final int[][] FACE = {
		// origine, axe s, axe t, normale ; cube de -1 à 1, y vers le haut
		{-1, 1, 1, 1, 0, 0, 0, -1, 0, 0, 0, 1},
		{1, 1, -1, -1, 0, 0, 0, -1, 0, 0, 0, -1},
		{-1, 1, -1, 0, 0, 1, 0, -1, 0, -1, 0, 0},
		{1, 1, 1, 0, 0, -1, 0, -1, 0, 1, 0, 0},
		{-1, 1, -1, 1, 0, 0, 0, 0, 1, 0, 1, 0},
		{-1, -1, 1, 1, 0, 0, 0, 0, -1, 0, -1, 0},
	};

	private @Nullable FloatingPlayerModel wide;
	private @Nullable FloatingPlayerModel slim;

	@Override
	public Class<SpaceSceneState> getRenderStateClass() {
		return SpaceSceneState.class;
	}

	@Override
	protected String getTextureLabel() {
		return "spacemenu";
	}

	@Override
	protected void renderToTexture(SpaceSceneState state, PoseStack poseStack, SubmitNodeCollector collector) {
		Minecraft minecraft = Minecraft.getInstance();
		int width = state.x1() - state.x0();
		int height = state.y1() - state.y0();
		// Origine en haut à gauche de l'écran, y vers le bas, en unités d'interface.
		poseStack.translate(-width / 2.0F, -height, 0.0F);
		for (Planet planet : SpaceScene.PLANETS) {
			submitPlanet(planet, state, width, height, poseStack, collector);
		}

		if (!state.player()) {
			return;
		}
		minecraft.gameRenderer.lighting().setupFor(Lighting.Entry.PLAYER_SKIN);
		if (wide == null) {
			wide = new FloatingPlayerModel(minecraft.getEntityModels().bakeLayer(ModelLayers.PLAYER));
			slim = new FloatingPlayerModel(minecraft.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM));
		}
		FloatingPlayerModel model = state.slim() ? slim : wide;
		float[] at = SpaceScene.playerPosition(state, width, height);
		float t = state.time();
		poseStack.pushPose();
		poseStack.translate(at[0], at[1], 0.0F);
		float blocks = at[2];
		poseStack.scale(blocks, blocks, blocks);
		poseStack.mulPose(Axis.ZP.rotationDegrees(-16.0F + (float) Math.sin(t * 0.3F) * 6.0F));
		poseStack.mulPose(Axis.YP.rotationDegrees(25.0F + (float) Math.sin(t * 0.18F) * 35.0F + state.lookX() * 12.0F));
		poseStack.mulPose(Axis.XP.rotationDegrees(14.0F + (float) Math.sin(t * 0.4F) * 6.0F));
		poseStack.translate(0.0F, -0.75F, 0.0F);
		collector.submitModel(model, t, poseStack, state.skin(), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0, null);
		poseStack.popPose();
	}

	private void submitPlanet(Planet planet, SpaceSceneState state, int width, int height, PoseStack poseStack, SubmitNodeCollector collector) {
		float[] at = SpaceScene.planetPosition(planet, state, width, height);
		float half = at[2];
		float t = state.time();
		Matrix3f turn = new Matrix3f()
			.rotateZ(planet.tilt())
			.rotateX(0.45F + t * planet.spinX())
			.rotateY(t * planet.spinY());
		record Quad(float depth, float[] xy, int color) {
		}
		List<Quad> quads = new ArrayList<>();
		Vector3f p = new Vector3f();
		Vector3f n = new Vector3f();
		for (int f = 0; f < 6; f++) {
			int[] d = FACE[f];
			turn.transform(n.set(d[9], d[10], d[11]));
			if (n.z <= 0.0F) {
				continue;
			}
			// Lumière venant d'en haut à gauche, un peu de face.
			float light = 0.55F + 0.45F * Math.max(0.0F, -n.x * 0.45F + n.y * 0.65F + n.z * 0.6F);
			float step = 2.0F / Planet.PIXELS;
			for (int ty = 0; ty < Planet.PIXELS; ty++) {
				for (int sx = 0; sx < Planet.PIXELS; sx++) {
					float[] xy = new float[8];
					float depth = 0.0F;
					for (int c = 0; c < 4; c++) {
						float s = (sx + (c == 1 || c == 2 ? 1 : 0)) * step;
						float tt = (ty + (c >= 2 ? 1 : 0)) * step;
						p.set(d[0] + d[3] * s + d[6] * tt, d[1] + d[4] * s + d[7] * tt, d[2] + d[5] * s + d[8] * tt);
						turn.transform(p);
						xy[c * 2] = at[0] + p.x * half;
						xy[c * 2 + 1] = at[1] - p.y * half;
						depth += p.z;
					}
					int color = shade(planet.faces()[f][ty][sx], light);
					quads.add(new Quad(depth, xy, color));
				}
			}
		}
		quads.sort((a, b) -> Float.compare(a.depth, b.depth));
		collector.submitCustomGeometry(poseStack, FLAT, (pose, buffer) -> {
			for (Quad q : quads) {
				quad(buffer, pose, q.xy, q.color);
			}
			// Coques lumineuses : le même cube en plus grand et transparent, faces avant seulement.
			for (float[] shell : SHELLS) {
				for (int f = 0; f < 6; f++) {
					int[] d = FACE[f];
					turn.transform(n.set(d[9], d[10], d[11]));
					if (n.z <= 0.0F) {
						continue;
					}
					float[] xy = new float[8];
					for (int c = 0; c < 4; c++) {
						float s = c == 1 || c == 2 ? 2.0F : 0.0F;
						float tt = c >= 2 ? 2.0F : 0.0F;
						p.set(d[0] + d[3] * s + d[6] * tt, d[1] + d[4] * s + d[7] * tt, d[2] + d[5] * s + d[8] * tt).mul(shell[0]);
						turn.transform(p);
						xy[c * 2] = at[0] + p.x * half;
						xy[c * 2 + 1] = at[1] - p.y * half;
					}
					quad(buffer, pose, xy, ARGB.color((int) (255 * shell[1]), planet.glow()));
				}
			}
		});
	}

	private static int shade(int rgb, float light) {
		return ARGB.color(255, Math.min(255, (int) (ARGB.red(rgb) * light)), Math.min(255, (int) (ARGB.green(rgb) * light)),
			Math.min(255, (int) (ARGB.blue(rgb) * light)));
	}

	private static void quad(VertexConsumer buffer, PoseStack.Pose pose, float[] xy, int color) {
		for (int c = 0; c < 4; c++) {
			buffer.addVertex(pose, xy[c * 2], xy[c * 2 + 1], 0.0F)
				.setColor(color)
				.setUv(0.5F, 0.5F)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightCoordsUtil.FULL_BRIGHT)
				.setNormal(pose, 0.0F, 0.0F, 1.0F);
		}
	}
}
