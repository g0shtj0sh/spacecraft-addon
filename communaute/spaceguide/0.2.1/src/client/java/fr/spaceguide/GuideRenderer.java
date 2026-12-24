package fr.spaceguide;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.render.block.WheelSuspensionRenderer;
import com.spacecraft.client.render.connected.ConnectedModel;
import com.spacecraft.client.render.connected.PaintedPart;
import com.spacecraft.client.suit.BodyRendering;
import com.spacecraft.client.suit.SeatedRendering;
import com.spacecraft.content.block.logistics.ConveyorTubeBlock;
import com.spacecraft.content.block.mech.WheelSuspensionBlock;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.grid.construction.MultiCellBlock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Dessine la scène en 3D dans l'écran du guide. */
final class GuideRenderer extends PictureInPictureRenderer<GuideView> {
	private static final RenderType BLOCKS = RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS);
	private static final RenderType GLASS = RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
	private static final Identifier DECK = SpaceGuideClient.id("textures/deck.png");
	private static final RenderType GLOW = RenderTypes.entityTranslucentEmissive(SpaceGuideClient.id("textures/white.png"));
	private static final int LIGHT = LightCoordsUtil.FULL_BRIGHT;
	private static final int[] NO_TINT = new int[0];
	private final RandomSource random = RandomSource.create();
	private final Map<BlockState, List<BlockStateModelPart>> models = new HashMap<>();
	private Object modelSet;

	@Override
	public Class<GuideView> getRenderStateClass() {
		return GuideView.class;
	}

	@Override
	protected String getTextureLabel() {
		return "spaceguide";
	}

	@Override
	protected void renderToTexture(GuideView view, PoseStack pose, SubmitNodeCollector collector) {
		Guide guide = view.guide();
		float width = view.x1() - view.x0(), height = view.y1() - view.y0();
		double now = view.time();
		int step = guide.stepAt(now);
		float[][][] frames = frames(guide);
		float[] box = frames[step][0].clone();
		if (step > 0) {
			// La caméra glisse d'une étape à l'autre.
			float k = Guide.ease((float) ((now - guide.steps.get(step).start()) / 0.8));
			for (int i = 0; i < 6; i++) {
				box[i] = frames[step - 1][0][i] + (box[i] - frames[step - 1][0][i]) * k;
			}
		}
		float dx = box[3] - box[0], dy = box[4] - box[1], dz = box[5] - box[2];
		// La scène entière tient dans le cadre, quel que soit l'angle.
		float round = (float) Math.sqrt(dx * dx + dz * dz);
		float unit = Math.min(width / (round + 0.1F), height / (round * 0.5F + dy * 0.88F + 0.3F)) * view.zoom();
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);
		pose.pushPose();
		pose.translate(0.0F, -height / 2.0F, 0.0F);
		pose.scale(unit, -unit, -unit);
		pose.mulPose(new Quaternionf().rotateX(view.pitch()).rotateY(view.yaw()));
		pose.translate(-(box[0] + box[3]) / 2.0F, -(box[1] + box[4]) / 2.0F, -(box[2] + box[5]) / 2.0F);
		double time = view.time();
		if (!guide.space) {
			deck(pose, collector, frames[step][1]);
		}
		Map<String, Map<BlockPos, BlockState>> tubes = new HashMap<>();
		for (Guide.Solid solid : guide.solids) {
			solid(guide, solid, time, tubes, pose, collector);
		}
		for (Guide.Actor actor : guide.actors) {
			if (time >= actor.start() && time < actor.end()) {
				actor(guide, actor, time, pose, collector);
			}
		}
		for (Guide.Prop prop : guide.props) {
			if (time >= prop.start() && time < prop.end()) {
				prop(prop, time, guide.view, pose, collector);
			}
		}
		for (Guide.Flow flow : guide.flows) {
			if (time >= flow.start() && time < flow.end()) {
				flow(flow, time, view.yaw(), pose, collector);
			}
		}
		collector.submitCustomGeometry(pose, GLOW, (at, buffer) -> {
			for (Guide.Flame flame : guide.flames) {
				if (time >= flame.start() && time < flame.end()) {
					flame(guide, flame, time, at, buffer);
				}
			}
			for (Guide.Zone zone : guide.zones) {
				if (time >= zone.start() && time < zone.end()) {
					zone(zone, time, at, buffer);
				}
			}
		});
		pose.popPose();
	}

	/** Pour chaque étape : ce que la caméra cadre, et la taille du sol. */
	static float[][][] frames(Guide guide) {
		if (guide.frames != null) {
			return guide.frames;
		}
		float[][][] frames = new float[guide.steps.size()][2][];
		float[] deck = {Float.MAX_VALUE, 0, Float.MAX_VALUE, -Float.MAX_VALUE, 1, -Float.MAX_VALUE};
		for (int i = 0; i < frames.length; i++) {
			Guide.Step step = guide.steps.get(i);
			double end = step.start() + step.length() - 0.01;
			for (Guide.Solid s : guide.solids) {
				if (s.start() < end && s.end() > step.start()) {
					float r = s.state().getBlock() instanceof WheelSuspensionBlock wheel ? (float) wheel.size().definition().width() + 0.4F : 0.0F;
					grow(deck, s.x() - r, s.y(), s.z() - r, s.x() + 1 + r, s.y() + 1, s.z() + 1 + r);
					// Tout le mouvement doit tenir dans le cadre, pas seulement la position finale.
					for (int n = 0; n <= (s.group().isEmpty() ? 0 : 12); n++) {
						Matrix4f at = groupAt(guide, s.group(), end - step.length() * n / 12.0);
						Vector3f moved = new Vector3f(s.x() + 0.5F, s.y() + 0.5F, s.z() + 0.5F).mulPosition(at);
						grow(deck, moved.x - 0.5F, moved.y - 0.5F, moved.z - 0.5F, moved.x + 0.5F, moved.y + 0.5F, moved.z + 0.5F);
					}
					for (MultiCellBlock.Cell cell : MultiCellBlock.secondaries(s.state(), BlockPos.ZERO)) {
						float x = s.x() + cell.pos().getX(), y = s.y() + cell.pos().getY(), z = s.z() + cell.pos().getZ();
						grow(deck, x, y, z, x + 1, y + 1, z + 1);
					}
				}
			}
			for (Guide.Actor a : guide.actors) {
				if (a.start() < end && a.end() > step.start() + 0.01) {
					for (int n = 0; n <= (a.group().isEmpty() ? 0 : 12); n++) {
						Vector3f at = new Vector3f(a.x(), a.y(), a.z()).mulPosition(groupAt(guide, a.group(), end - step.length() * n / 12.0));
						grow(deck, at.x - 0.5F, at.y, at.z - 0.5F, at.x + 0.5F, at.y + 2.0F, at.z + 0.5F);
					}
				}
			}
			for (Guide.Prop p : guide.props) {
				if (p.start() < end && p.end() > step.start() + 0.01) {
					float r = p.size() * 0.5F;
					grow(deck, p.x() - r, Math.max(0.0F, p.y() - r), p.z() - r, p.x() + r, p.y() + r, p.z() + r);
				}
			}
			float[] floor = deck.clone();
			for (int axis = 0; axis <= 2; axis += 2) {
				floor[axis] = (float) Math.floor(floor[axis] + 0.01F) - 1.0F;
				floor[axis + 3] = (float) Math.ceil(floor[axis + 3] - 0.01F) + 1.0F;
				float more = Math.max(0.0F, 4.0F - (floor[axis + 3] - floor[axis])) / 2.0F;
				floor[axis] -= (float) Math.ceil(more);
				floor[axis + 3] += (float) Math.floor(more);
			}
			float[] seen = floor.clone();
			for (Guide.Zone z : guide.zones) {
				if (z.start() < end && z.end() > step.start() + 0.01) {
					grow(seen, z.x0(), z.y0(), z.z0(), z.x1(), z.y1(), z.z1());
				}
			}
			for (Guide.Flow f : guide.flows) {
				if (f.start() < end && f.end() > step.start() + 0.01) {
					for (int p = 0; p < f.path().length; p += 3) {
						grow(seen, f.path()[p], f.path()[p + 1], f.path()[p + 2], f.path()[p], f.path()[p + 1] + (f.item() != null ? 1.3F : 0.8F), f.path()[p + 2]);
					}
				}
			}
			frames[i] = new float[][] {seen, floor};
		}
		return guide.frames = frames;
	}

	private static void grow(float[] box, float x0, float y0, float z0, float x1, float y1, float z1) {
		box[0] = Math.min(box[0], x0);
		box[1] = Math.min(box[1], y0);
		box[2] = Math.min(box[2], z0);
		box[3] = Math.max(box[3], x1);
		box[4] = Math.max(box[4], y1);
		box[5] = Math.max(box[5], z1);
	}

	static Matrix4f groupAt(Guide guide, String group, double time) {
		Matrix4f total = new Matrix4f();
		if (!group.isEmpty()) {
			for (Guide.Motion motion : guide.motions) {
				if (motion.group().equals(group) && time >= motion.start()) {
					total.mul(motion.at().apply((float) (time - motion.start())));
				}
			}
		}
		return total;
	}

	private void solid(Guide guide, Guide.Solid solid, double time, Map<String, Map<BlockPos, BlockState>> tubes, PoseStack pose, SubmitNodeCollector collector) {
		if (time < solid.start() || time >= solid.end()) {
			return;
		}
		float in = solid.drop() ? Guide.ease((float) ((time - solid.start()) / 0.35)) : 1.0F;
		pose.pushPose();
		Matrix4f moved = groupAt(guide, solid.group(), time);
		if (solid.state().is(ModBlocks.PISTON_TUBE_PART)) {
			// La tige relie le piston à sa tête : elle s'allonge avec elle.
			float length = groupAt(guide, "head", time).m31();
			if (length > 0.01F) {
				pose.translate(solid.x(), solid.y(), solid.z());
				pose.scale(1.0F, length, 1.0F);
				model(solid.state(), pose, collector);
			}
			pose.popPose();
			return;
		}
		pose.mulPose(moved);
		pose.translate(solid.x(), solid.y() + (1.0F - in) * 0.8F, solid.z());
		if (in < 1.0F) {
			pose.translate(0.5F, 0.0F, 0.5F);
			pose.scale(0.4F + 0.6F * in, 0.4F + 0.6F * in, 0.4F + 0.6F * in);
			pose.translate(-0.5F, 0.0F, -0.5F);
		}
		BlockState state = solid.state();
		if (state.getBlock() instanceof ConveyorTubeBlock) {
			state = Guide.connect(state, BlockPos.containing(solid.x() + 0.01, solid.y() + 0.01, solid.z() + 0.01),
				tubes.computeIfAbsent(solid.group(), group -> guide.cells(group, time)));
		}
		if (!connected(guide, solid, state, time, pose, collector)) {
			model(state, pose, collector);
		}
		if (state.getBlock() instanceof WheelSuspensionBlock wheel) {
			Direction mount = WheelSuspensionBlock.mount(state);
			var size = wheel.size();
			// La roue tourne d'autant que le véhicule avance (vers le nord).
			float roll = moved.m32() / (float) size.definition().radius() * mount.getStepX();
			WheelSuspensionRenderer.submitWheel(pose, collector, size, mount, 0.0, Guides.squeeze(size), roll, 0.0F, false, LIGHT);
		}
		for (MultiCellBlock.Cell cell : MultiCellBlock.secondaries(solid.state(), BlockPos.ZERO)) {
			pose.pushPose();
			pose.translate(cell.pos().getX(), cell.pos().getY(), cell.pos().getZ());
			model(cell.state(), pose, collector);
			pose.popPose();
		}
		pose.popPose();
	}

	/** Armures et vitres : comme dans le monde, sans joints entre voisins, et avec leur peinture. */
	private boolean connected(Guide guide, Guide.Solid solid, BlockState state, double time, PoseStack pose, SubmitNodeCollector collector) {
		if (!(Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state) instanceof ConnectedModel model)) {
			return false;
		}
		BlockPos at = BlockPos.containing(solid.x() + 0.01, solid.y() + 0.01, solid.z() + 0.01);
		BlockStateModelPart part = model.resolve(SceneLevel.of(guide, solid.group(), time), at, state);
		if (part instanceof PaintedPart painted) {
			boolean glass = (painted.materialFlags() & BakedQuad.FLAG_TRANSLUCENT) != 0;
			collector.submitCustomGeometry(pose, glass ? GLASS : BLOCKS, (last, buffer) -> {
				for (int side = 0; side <= 6; side++) {
					for (BakedQuad quad : painted.getQuads(side == 6 ? null : Direction.values()[side])) {
						Direction facing = quad.direction();
						int color = painted.color(quad);
						for (int corner = 0; corner < 4; corner++) {
							var p = quad.position(corner);
							long uv = quad.packedUV(corner);
							buffer.addVertex(last, p.x(), p.y(), p.z()).setColor(color).setUv(UVPair.unpackU(uv), UVPair.unpackV(uv))
								.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(last, facing.getStepX(), facing.getStepY(), facing.getStepZ());
						}
					}
				}
			});
		} else if (part != null) {
			collector.submitBlockModel(pose, BLOCKS, List.of(part), NO_TINT, LIGHT, OverlayTexture.NO_OVERLAY, 0);
		}
		return true;
	}

	/** Le joueur, dans sa tenue du moment, quoi qu'il fasse réellement dans le monde. */
	private static void actor(Guide guide, Guide.Actor actor, double time, PoseStack pose, SubmitNodeCollector collector) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		var dispatcher = mc.getEntityRenderDispatcher();
		if (!(dispatcher.getRenderer(mc.player).createRenderState(mc.player, 1.0F) instanceof AvatarRenderState state)) {
			return;
		}
		state.shadowPieces.clear();
		state.outlineColor = 0;
		state.nameTag = null;
		state.scoreText = null;
		state.leashStates = null;
		state.lightCoords = LIGHT;
		state.isInvisible = state.isInvisibleToPlayer = state.isSpectator = false;
		state.displayFireAnimation = state.hasRedOverlay = false;
		state.isCrouching = state.isDiscrete = state.isFallFlying = state.isVisuallySwimming = state.isInWater = state.isAutoSpinAttack = state.isUsingItem = false;
		state.shouldApplyFlyingYRot = false;
		state.swimAmount = state.walkAnimationSpeed = state.walkAnimationPos = state.deathTime = 0.0F;
		state.bedOrientation = null;
		state.pose = Pose.STANDING;
		state.passengerOffset = null;
		state.isPassenger = actor.pose().equals("assis") || actor.pose().equals("cabine");
		state.bodyRot = 180.0F + actor.turn();
		state.yRot = 0.0F;
		state.xRot = actor.look();
		state.ageInTicks = (float) time * 20.0F;
		state.setData(BodyRendering.BODY, null);
		state.setData(com.spacecraft.client.ship.AttachedRendering.SHIP_FRAME, null);
		state.setData(SeatedRendering.COCKPIT_POSE, actor.pose().equals("cabine") ? Boolean.TRUE : null);
		state.mainArm = state.attackArm = HumanoidArm.RIGHT;
		state.leftHandItemState.clear();
		state.leftHandItemStack = ItemStack.EMPTY;
		state.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		state.rightHandItemState.clear();
		state.rightHandItemStack = actor.held() == null ? ItemStack.EMPTY : actor.held();
		state.rightArmPose = actor.held() == null ? HumanoidModel.ArmPose.EMPTY : actor.pose().equals("vise") ? HumanoidModel.ArmPose.CROSSBOW_HOLD : HumanoidModel.ArmPose.ITEM;
		if (actor.held() != null) {
			mc.getItemModelResolver().updateForTopItem(state.rightHandItemState, actor.held(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, mc.level, null, 0);
		}
		// Un clic toutes les 1,2 s, comme quelqu'un qui pose des blocs.
		state.attackTime = actor.pose().equals("tape") ? Math.min(1.0F, (float) ((time - actor.start()) % 1.2) / 0.35F) % 1.0F : 0.0F;
		pose.pushPose();
		pose.mulPose(groupAt(guide, actor.group(), time));
		pose.translate(actor.x(), actor.y(), actor.z());
		dispatcher.submit(state, new CameraRenderState(), 0.0, 0.0, 0.0, pose, collector);
		pose.popPose();
	}

	private static void prop(Guide.Prop prop, double time, float view, PoseStack pose, SubmitNodeCollector collector) {
		Minecraft mc = Minecraft.getInstance();
		ItemStackRenderState shown = new ItemStackRenderState();
		mc.getItemModelResolver().updateForTopItem(shown, prop.item(), ItemDisplayContext.FIXED, mc.level, null, 0);
		float in = Guide.ease((float) ((time - prop.start()) / 0.35)) * prop.size();
		pose.pushPose();
		pose.translate(prop.x(), prop.y() + (float) Math.sin(time * 1.6) * 0.04F, prop.z());
		pose.scale(in, in, in);
		pose.mulPose(new Quaternionf().rotateY(-view + (float) Math.sin(time * 0.8) * 0.6F));
		shown.submit(pose, collector, LIGHT, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	private void model(BlockState state, PoseStack pose, SubmitNodeCollector collector) {
		var set = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		if (set != modelSet) {
			modelSet = set;
			models.clear();
		}
		List<BlockStateModelPart> parts = models.computeIfAbsent(state, key -> {
			List<BlockStateModelPart> found = new ArrayList<>();
			random.setSeed(42L);
			set.get(key).collectParts(random, found);
			return found;
		});
		if (!parts.isEmpty()) {
			collector.submitBlockModel(pose, BLOCKS, parts, NO_TINT, LIGHT, OverlayTexture.NO_OVERLAY, 0);
		}
	}

	private static void deck(PoseStack pose, SubmitNodeCollector collector, float[] box) {
		int x0 = (int) box[0], z0 = (int) box[2], x1 = (int) box[3], z1 = (int) box[5];
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(DECK), (at, buffer) -> {
			for (int x = x0; x < x1; x++) {
				for (int z = z0; z < z1; z++) {
					boolean edge = x == x0 || z == z0 || x == x1 - 1 || z == z1 - 1;
					float u = edge ? 0.5F : 0.0F;
					quad(at, buffer, -1, u, 0, u + 0.5F, 0.5F, 0, 1, 0, x, 0, z, x, 0, z + 1, x + 1, 0, z + 1, x + 1, 0, z);
				}
			}
			float d = -0.35F;
			for (int x = x0; x < x1; x++) {
				quad(at, buffer, -1, 0, 0.5F, 0.5F, 0.675F, 0, 0, 1, x, 0, z1, x, d, z1, x + 1, d, z1, x + 1, 0, z1);
				quad(at, buffer, -1, 0, 0.5F, 0.5F, 0.675F, 0, 0, -1, x + 1, 0, z0, x + 1, d, z0, x, d, z0, x, 0, z0);
			}
			for (int z = z0; z < z1; z++) {
				quad(at, buffer, -1, 0, 0.5F, 0.5F, 0.675F, 1, 0, 0, x1, 0, z + 1, x1, d, z + 1, x1, d, z, x1, 0, z);
				quad(at, buffer, -1, 0, 0.5F, 0.5F, 0.675F, -1, 0, 0, x0, 0, z, x0, d, z, x0, d, z + 1, x0, 0, z + 1);
			}
		});
	}

	/** u0..v1 : premier coin en haut à gauche, puis en bas, puis à droite. */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int color, float u0, float v0, float u1, float v1, float nx, float ny, float nz, float... p) {
		float[] uv = {u0, v0, u0, v1, u1, v1, u1, v0};
		for (int i = 0; i < 4; i++) {
			buffer.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(color).setUv(uv[i * 2], uv[i * 2 + 1])
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(pose, nx, ny, nz);
		}
	}

	private static void box(PoseStack.Pose pose, VertexConsumer buffer, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
		float[][] faces = {
			{x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1}, {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0},
			{x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0}, {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1},
			{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1}};
		Vector3f v = new Vector3f();
		for (float[] f : faces) {
			for (int i = 0; i < 4; i++) {
				m.transformPosition(v.set(f[i * 3], f[i * 3 + 1], f[i * 3 + 2]));
				f[i * 3] = v.x;
				f[i * 3 + 1] = v.y;
				f[i * 3 + 2] = v.z;
			}
			quad(pose, buffer, color, 0, 0, 1, 1, 0, 1, 0, f);
		}
	}

	private static float[] along(float[] path, float distance) {
		for (int i = 0; i + 5 < path.length; i += 3) {
			float dx = path[i + 3] - path[i], dy = path[i + 4] - path[i + 1], dz = path[i + 5] - path[i + 2];
			float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (distance <= length) {
				float k = length == 0.0F ? 0.0F : distance / length;
				return new float[] {path[i] + dx * k, path[i + 1] + dy * k, path[i + 2] + dz * k};
			}
			distance -= length;
		}
		return null;
	}

	private void flow(Guide.Flow flow, double time, float yaw, PoseStack pose, SubmitNodeCollector collector) {
		boolean item = flow.item() != null;
		float gap = item ? 1.5F : flow.speed() > 5.0F ? 3.0F : 0.8F;
		float head = (float) (time - flow.start()) * flow.speed();
		ItemStackRenderState shown = new ItemStackRenderState();
		if (item) {
			Minecraft minecraft = Minecraft.getInstance();
			minecraft.getItemModelResolver().updateForTopItem(shown, flow.item(), ItemDisplayContext.FIXED, minecraft.level, null, 0);
		}
		List<float[]> points = new ArrayList<>();
		for (float d = head % gap; d < 60.0F; d += gap) {
			float[] at = along(flow.path(), d);
			if (at == null) {
				break;
			}
			if (d <= head) {
				points.add(at);
			}
		}
		if (item) {
			for (float[] at : points) {
				pose.pushPose();
				pose.translate(at[0], at[1] + 0.8F, at[2]);
				pose.scale(0.8F, 0.8F, 0.8F);
				// Toujours à peu près face à nous, avec un léger balancement.
				pose.mulPose(new Quaternionf().rotateY(-yaw + (float) Math.sin(time * 2.0) * 0.5F));
				shown.submit(pose, collector, LIGHT, OverlayTexture.NO_OVERLAY, 0);
				pose.popPose();
			}
			return;
		}
		Matrix4f still = new Matrix4f();
		collector.submitCustomGeometry(pose, GLOW, (at, buffer) -> {
			for (float[] p : points) {
				float y = p[1] + (flow.speed() > 5.0F ? 0.0F : 0.62F);
				box(at, buffer, still, p[0] - 0.09F, y - 0.09F, p[2] - 0.09F, p[0] + 0.09F, y + 0.09F, p[2] + 0.09F, 0xFF000000 | flow.color());
				box(at, buffer, still, p[0] - 0.17F, y - 0.17F, p[2] - 0.17F, p[0] + 0.17F, y + 0.17F, p[2] + 0.17F, 0x50000000 | flow.color());
			}
		});
	}

	private static void flame(Guide guide, Guide.Flame flame, double time, PoseStack.Pose pose, VertexConsumer buffer) {
		Matrix4f m = groupAt(guide, flame.group(), time).translate(flame.x(), flame.y(), flame.z())
			.rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(flame.direction()).normalize()));
		float flicker = 0.88F + 0.12F * (float) Math.sin(time * 41.0) * (float) Math.sin(time * 27.0);
		float s = flame.size();
		for (int i = 0; i < 4; i++) {
			float w = s * (0.36F - i * 0.075F), from = 0.45F + i * 0.36F * s * flicker, to = from + 0.36F * s * flicker;
			box(pose, buffer, m, -w, from, -w, w, to, w, ARGB.color(190 - i * 38, flame.color()));
			box(pose, buffer, m, -w * 0.5F, from, -w * 0.5F, w * 0.5F, to, w * 0.5F, ARGB.color(225 - i * 40, 0xFFFFFF));
		}
	}

	private static void zone(Guide.Zone z, double time, PoseStack.Pose pose, VertexConsumer buffer) {
		Matrix4f still = new Matrix4f();
		float in = Guide.ease((float) ((time - z.start()) / 0.5));
		float beat = z.outline() ? 0.65F + 0.35F * (float) Math.sin(time * 5.0) : 0.8F;
		float e = z.outline() ? 0.04F + 0.03F * beat : 0.0F;
		float x0 = z.x0() - e, y0 = z.y0() - e, z0 = z.z0() - e, x1 = z.x1() + e, y1 = z.y1() + e, z1 = z.z1() + e;
		int line = ARGB.color((int) (255 * in * beat), z.color());
		float w = z.outline() ? 0.035F : 0.025F;
		for (int i = 0; i < 4; i++) {
			float a = (i & 1) == 0 ? 0 : 1, b = (i & 2) == 0 ? 0 : 1;
			float y = y0 + (y1 - y0) * a, zz = z0 + (z1 - z0) * b, x = x0 + (x1 - x0) * a;
			box(pose, buffer, still, x0 - w, y - w, zz - w, x1 + w, y + w, zz + w, line);
			box(pose, buffer, still, x - w, y0 - w, zz - w, x + w, y1 + w, zz + w, line);
			float yy = y0 + (y1 - y0) * b;
			box(pose, buffer, still, x - w, yy - w, z0 - w, x + w, yy + w, z1 + w, line);
		}
		if (!z.outline()) {
			box(pose, buffer, still, x0, y0, z0, x1, y1, z1, ARGB.color((int) (46 * in), z.color()));
		}
	}
}
