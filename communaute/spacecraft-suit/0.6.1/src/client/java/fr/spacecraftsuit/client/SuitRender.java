package fr.spacecraftsuit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.spacecraftsuit.Finish;
import fr.spacecraftsuit.Marking;
import fr.spacecraftsuit.PieceLook;
import fr.spacecraftsuit.SuitLook;
import fr.spacecraftsuit.SuitSlot;
import fr.spacecraftsuit.SuitStatus;
import fr.spacecraftsuit.VisorLook;
import fr.spacecraftsuit.client.model.Material;
import fr.spacecraftsuit.client.model.PieceModel;
import fr.spacecraftsuit.client.model.Quad;
import fr.spacecraftsuit.client.model.SuitModels;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.joml.Vector3f;

/** Dessine le scaphandre, os par os, sur la pose déjà calculée du joueur. */
public final class SuitRender {
	/**
	 * Ce qu'il faut pour dessiner un scaphandre.
	 *
	 * @param visorOpen 0 fermée, 1 relevée
	 * @param fog       buée sur la vitre, de 0 à 1
	 * @param thrust    force des flammes, de 0 à 1
	 * @param cape      angle de la cape avec le dos, en degrés
	 */
	public record State(SuitLook look, float visorOpen, SuitStatus.Oxygen oxygen, float fog, float thrust, float cape) {
		/** Un scaphandre au repos, visière fermée : porte-scaphandre et vignettes. */
		public static State still(SuitLook look) {
			return new State(look, 0.0F, SuitStatus.Oxygen.GOOD, 0.0F, 0.0F, CAPE_REST);
		}

		public State withCape(float angle) {
			return new State(look, visorOpen, oxygen, fog, thrust, angle);
		}
	}

	/** Couleurs d'une pièce au moment de dessiner. */
	record Paint(PieceLook piece, int glass, int lights, int eyes) {
		int of(Material material) {
			return switch (material) {
				case MAIN -> 0xFF000000 | piece.main();
				case DETAIL -> 0xFF000000 | piece.detail();
				case GLASS -> glass;
				case EYES -> 0xFF000000 | eyes;
				case GLOW, FLAME -> 0xFF000000 | lights;
				default -> 0xFF000000 | material.fixedColor();
			};
		}
	}

	public static final RenderStateDataKey<State> KEY = RenderStateDataKey.create(() -> "spacecraft_suit:look");

	/** Une cape pend un peu en arrière, pour ne pas traverser les jambes. */
	public static final float CAPE_REST = 6.0F;
	private static final float CAPE_HINGE_Z = 3.0F;
	private static final int CLEAR_GLASS = 0x40BFE4F2;
	private static final int RED_EYES = 0xFF2418;
	private static final int LOW_LIGHTS = 0xFF8A1E;
	private static final int CRITICAL_LIGHTS = 0xFF2A20;
	private static final int CRITICAL_LIGHTS_DIM = 0x5A0A08;
	private static final float HINGE_Y = -4.6F;
	private static final float HINGE_Z = -0.5F;
	private static final float OPEN_ANGLE = (float) Math.toRadians(-94.0);
	/** À mi-course, la visière s'écarte un peu pour ne pas traverser l'angle du casque. */
	private static final float SWING_OUT = 0.16F;

	private SuitRender() {
	}

	public static void submitAll(SuitBones bones, State state, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay) {
		for (SuitSlot slot : SuitSlot.ALL) {
			if (slot != SuitSlot.ACCESSORY) {
				submitSlot(bones.of(slot), slot, state, poseStack, collector, light, overlay);
			}
		}
		Paint paint = paint(state, SuitSlot.ACCESSORY);
		for (int i = 0; i < SuitSlot.ACCESSORY.models(); i++) {
			if (state.look.wears(i)) {
				poseStack.pushPose();
				bones.ofAccessory(i).translateAndRotate(poseStack);
				submitQuads(SuitModels.get(SuitSlot.ACCESSORY, i).fixed(), paint, poseStack, collector, light, overlay);
				poseStack.popPose();
			}
		}
		submitMarking(bones.body(), state, poseStack, collector, light, overlay);
	}

	static Paint paint(State state, SuitSlot slot) {
		VisorLook visor = state.look.visor();
		int eyes = visor.type() == VisorLook.Type.CLEAR ? RED_EYES : visor.color();
		return new Paint(state.look.piece(slot), glass(state), lights(state), eyes);
	}

	private static int glass(State state) {
		VisorLook visor = state.look.visor();
		int glass = switch (visor.type()) {
			case CLEAR -> CLEAR_GLASS;
			case OPAQUE -> 0xFF000000 | visor.color();
			case TINTED -> visor.opacity() * 255 / 100 << 24 | visor.color();
		};
		return state.fog <= 0.0F ? glass : ARGB.srgbLerp(state.fog * 0.75F, glass, 0xF0E4EEF2);
	}

	private static int lights(State state) {
		return switch (state.oxygen) {
			case GOOD -> state.look.lights();
			case LOW -> LOW_LIGHTS;
			case CRITICAL -> Util.getMillis() / 350L % 2L == 0L ? CRITICAL_LIGHTS : CRITICAL_LIGHTS_DIM;
		};
	}

	public static void submitSlot(
		ModelPart bone, SuitSlot slot, State state, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay
	) {
		int index = slot.modelOf(state.look.piece(slot).choice());
		if (index < 0) {
			return;
		}
		PieceModel model = SuitModels.get(slot, index);
		Paint paint = paint(state, slot);
		poseStack.pushPose();
		bone.translateAndRotate(poseStack);
		submitQuads(model.fixed(), paint, poseStack, collector, light, overlay);
		if (!model.moving().isEmpty() && slot == SuitSlot.BACKPACK) {
			poseStack.pushPose();
			swingCape(poseStack, state.cape);
			submitQuads(model.moving(), paint, poseStack, collector, light, overlay);
			poseStack.popPose();
		} else if (!model.moving().isEmpty()) {
			float open = state.visorOpen;
			float out = 1.0F + SWING_OUT * Mth.sin(Mth.PI * open);
			poseStack.pushPose();
			poseStack.translate(0.0F, HINGE_Y / 16.0F, HINGE_Z / 16.0F);
			poseStack.mulPose(Axis.XP.rotation(OPEN_ANGLE * open));
			poseStack.scale(1.0F, out, out);
			poseStack.translate(0.0F, -HINGE_Y / 16.0F, -HINGE_Z / 16.0F);
			submitQuads(model.moving(), paint, poseStack, collector, light, overlay);
			poseStack.popPose();
		}
		if (!model.nano().isEmpty()) {
			submitNano(model.nano(), paint, state.visorOpen, poseStack, collector, light, overlay);
		}
		if (!model.flames().isEmpty() && state.thrust > 0.01F) {
			submitFlames(model.flames(), paint, state.thrust, poseStack, collector);
		}
		poseStack.popPose();
	}

	private static void submitNano(
		List<Quad> quads, Paint paint, float open, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay
	) {
		if (open <= 0.0F) {
			submitQuads(quads, paint, poseStack, collector, light, overlay);
		} else if (open < 1.0F) {
			RenderType solid = RenderTypes.entitySolid(SuitModels.texture(paint.piece.finish()));
			collector.submitCustomGeometry(poseStack, solid, (pose, buffer) -> NanoFold.emit(quads, paint, open, pose, buffer, light, overlay));
		}
	}

	/** Matières qui éclairent d'elles-mêmes. */
	static boolean shines(Quad quad) {
		return quad.material() == Material.GLOW || quad.material() == Material.EYES;
	}

	private static void swingCape(PoseStack poseStack, float angle) {
		poseStack.translate(0.0F, 0.0F, CAPE_HINGE_Z / 16.0F);
		poseStack.mulPose(Axis.XP.rotationDegrees(angle));
		poseStack.translate(0.0F, 0.0F, -CAPE_HINGE_Z / 16.0F);
	}

	private static void submitQuads(
		List<Quad> quads, Paint paint, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay
	) {
		boolean seeThrough = paint.glass >>> 24 != 255;
		Predicate<Quad> isGlass = q -> q.material() == Material.GLASS;
		RenderType solid = RenderTypes.entitySolid(SuitModels.texture(paint.piece.finish()));
		collector.submitCustomGeometry(poseStack, solid, (pose, buffer) -> {
			for (Quad quad : quads) {
				if (!seeThrough || !isGlass.test(quad)) {
					emit(quad, paint, pose, buffer, light, overlay);
				}
			}
		});
		if (seeThrough && quads.stream().anyMatch(isGlass)) {
			// Après le corps et le casque, pour que le visage reste visible derrière la vitre.
			RenderType translucent = RenderTypes.entityTranslucent(SuitModels.texture(Finish.MATTE));
			collector.order(1).submitCustomGeometry(poseStack, translucent, (pose, buffer) -> {
				for (Quad quad : quads) {
					if (isGlass.test(quad)) {
						emit(quad, paint, pose, buffer, light, overlay);
					}
				}
			});
		}
	}

	private static void emit(Quad quad, Paint paint, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay) {
		int color = paint.of(quad.material());
		int lit = shines(quad) ? LightCoordsUtil.FULL_BRIGHT : light;
		for (int i = 0; i < 4; i++) {
			Vector3f p = quad.corners()[i];
			vertex(quad, i, p.y, color, pose, buffer, lit, overlay);
		}
	}

	private static void vertex(Quad quad, int i, float y, int color, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay) {
		Vector3f p = quad.corners()[i];
		Vector3f normal = quad.normal();
		buffer.addVertex(pose, p.x / 16.0F, y / 16.0F, p.z / 16.0F)
			.setColor(color)
			.setUv(quad.us()[i], quad.vs()[i])
			.setOverlay(overlay)
			.setLight(light)
			.setNormal(pose, normal.x, normal.y, normal.z);
	}

	/** Flammes qui vacillent, vives à la tuyère et transparentes au bout. */
	private static void submitFlames(List<Quad> flames, Paint paint, float thrust, PoseStack poseStack, SubmitNodeCollector collector) {
		float time = Util.getMillis() % 100000L / 1000.0F;
		float length = thrust * (0.85F + 0.15F * Mth.sin(time * 47.0F) + 0.10F * Mth.sin(time * 83.0F));
		int outer = ARGB.srgbLerp(0.15F, 0xFF000000 | paint.lights, 0xFFFFFFFF);
		RenderType type = RenderTypes.entityTranslucentEmissive(SuitModels.texture(Finish.MATTE));
		collector.order(1).submitCustomGeometry(poseStack, type, (pose, buffer) -> {
			for (Quad quad : flames) {
				float top = Float.MAX_VALUE;
				float bottom = -Float.MAX_VALUE;
				for (Vector3f p : quad.corners()) {
					top = Math.min(top, p.y);
					bottom = Math.max(bottom, p.y);
				}
				if (bottom - top < 0.5F) {
					continue; // dessus et dessous : une flamme n'a pas de bout net
				}
				// La flamme longue et fine est le cœur, plus clair.
				int color = bottom - top > 6.0F ? 0xFFFFFFFF : outer;
				for (int i = 0; i < 4; i++) {
					float y = quad.corners()[i].y;
					boolean end = y > top + 0.1F;
					vertex(quad, i, end ? top + (y - top) * length : y, ARGB.color(end ? 0 : (int) (200 * thrust), color),
						pose, buffer, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
				}
			}
		});
	}

	private static void submitMarking(ModelPart body, State state, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay) {
		SuitLook look = state.look;
		Marking marking = look.marking();
		if (marking.text().isBlank()) {
			return;
		}
		int torso = look.piece(SuitSlot.TORSO).choice();
		int back = look.piece(SuitSlot.BACKPACK).choice();
		Paint paint = new Paint(look.piece(SuitSlot.TORSO), 0, 0, 0);
		poseStack.pushPose();
		body.translateAndRotate(poseStack);
		if (marking.chest()) {
			boolean over = SuitModels.wearsBandolier(look);
			submitQuads(SuitModels.chestPlate(torso, over).fixed(), paint, poseStack, collector, light, overlay);
			submitText(marking, false, SuitModels.chestTop(torso) + 1.1F, SuitModels.chestDepth(torso, over), 6.1F, 1.7F, poseStack, collector, light);
		}
		if (marking.back()) {
			if (back == SuitModels.CAPE_CHOICE) {
				swingCape(poseStack, state.cape);
			}
			submitQuads(SuitModels.backPlate(back).fixed(), paint, poseStack, collector, light, overlay);
			submitText(marking, true, SuitModels.backTop(back) + 1.2F, SuitModels.backDepth(back), 6.3F, 2.0F, poseStack, collector, light);
		}
		poseStack.popPose();
	}

	/** Écrit le texte, centré et ajusté à la plaque. */
	private static void submitText(
		Marking marking, boolean back, float centerY, float depth, float maxWidth, float maxHeight,
		PoseStack poseStack, SubmitNodeCollector collector, int light
	) {
		Font font = Minecraft.getInstance().font;
		Component text = Component.literal(marking.text());
		int width = font.width(text) - 1;
		float scale = Math.min(maxHeight / 7.0F, maxWidth / width) / 16.0F;
		poseStack.pushPose();
		poseStack.translate(0.0F, centerY / 16.0F, (depth + (back ? 0.04F : -0.04F)) / 16.0F);
		if (back) {
			poseStack.mulPose(Axis.YP.rotation(Mth.PI));
		}
		poseStack.scale(scale, scale, -scale);
		collector.order(1).submitText(poseStack, -width / 2.0F, -3.5F, text.getVisualOrderText(), false,
			Font.DisplayMode.POLYGON_OFFSET, light, 0xFF000000 | marking.color(), 0, 0);
		poseStack.popPose();
	}

	/** Remplit un scaphandre vide d'une silhouette sombre. */
	public static void submitMannequin(SuitBones bones, PoseStack poseStack, SubmitNodeCollector collector, int light) {
		Paint paint = new Paint(SuitLook.DEFAULT.piece(SuitSlot.TORSO), 0, 0, 0);
		ModelPart[] parts = {bones.head(), bones.body(), bones.rightArm(), bones.leftArm(), bones.rightLeg(), bones.leftLeg()};
		int[] shapes = {0, 1, 2, 2, 3, 3};
		for (int i = 0; i < parts.length; i++) {
			poseStack.pushPose();
			parts[i].translateAndRotate(poseStack);
			submitQuads(SuitModels.mannequin(shapes[i]).fixed(), paint, poseStack, collector, light, OverlayTexture.NO_OVERLAY);
			poseStack.popPose();
		}
	}
}
