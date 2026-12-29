package com.spacecraftcombat.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.client.render.ship.ShipPartRenderers;
import com.spacecraft.client.render.ship.ShipRenderState;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.content.CombatBlock;
import com.spacecraftcombat.content.CombatContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/** Parties mobiles des armes et de la tourelle anti-IEM, à bord d'un vaisseau comme posées au sol. Le socle est dans le maillage du bloc. */
public final class ArmRenderer implements ShipPartRenderers.ShipPartRenderer<List<ArmRenderer.Head>> {
	private static final int FULL_LIGHT = 0xF000F0;
	private static final String DOWN = "desactive";

	/** Une arme prête à dessiner. {@code clip} vide au repos, {@code down} en secondes d'extinction. */
	public record Head(BlockPos pos, BlockState state, int light, ArmMotions.@Nullable Pose pose, float down, @Nullable Vec3 aim, float idle) {
	}

	private record Found(long version, List<BlockPos> cells) {
	}

	private static final Map<ShipEntity, Found> CELLS = new WeakHashMap<>();

	static boolean moving(BlockState state) {
		if (!(state.getBlock() instanceof CombatBlock block) || block.role() == CombatBlock.Role.DEVICE || block.role() == CombatBlock.Role.GENERATOR || MultiCellBlock.isSecondary(state)) {
			return false;
		}
		BuildStage stage = BuildStage.of(state);
		return stage == BuildStage.COMPLETE || stage == BuildStage.DAMAGED;
	}

	private static List<BlockPos> cells(ShipEntity ship) {
		long version = ship.getStorage().contentVersion();
		Found found = CELLS.get(ship);
		if (found == null || found.version() != version) {
			List<BlockPos> cells = new ArrayList<>();
			ship.getStorage().forEachBlock((x, y, z, state) -> {
				if (moving(state)) {
					cells.add(new BlockPos(x, y, z));
				}
			});
			CELLS.put(ship, found = new Found(version, List.copyOf(cells)));
		}
		return found.cells();
	}

	@Override
	public @Nullable List<Head> extract(ShipEntity ship, ShipRenderState state, float partialTicks) {
		List<BlockPos> cells = cells(ship);
		if (cells.isEmpty()) {
			return null;
		}
		double now = ship.level().getGameTime() + partialTicks;
		ClientShipState client = ship.getClientExtension() instanceof ClientShipState found ? found : null;
		List<Head> heads = new ArrayList<>(cells.size());
		for (BlockPos pos : cells) {
			int light = client == null ? state.lightCoords : client.sectionLight(SectionPos.asLong(pos));
			heads.add(head(ship.getId(), pos, ship.getStorage().getBlockState(pos), light, now));
		}
		return heads;
	}

	private static Head head(int ship, BlockPos pos, BlockState state, int light, double now) {
		ArmMotions.Motion motion = ArmMotions.get(ship, pos.asLong());
		float idle = (float) (now % 80 / 20);
		if (motion == null) {
			return new Head(pos, state, light, null, 0, null, idle);
		}
		ArmModel model = ArmModel.of(((CombatBlock) state.getBlock()).id());
		ArmModel.Clip down = model.clips().get(DOWN);
		Vec3 aim = motion.aim(now);
		return new Head(pos, state, light, motion.pose(model, now), down == null ? 0 : motion.down(now, down.length()),
			aim.lengthSqr() < 1e-6 ? null : aim, idle);
	}

	@Override
	public void submit(List<Head> heads, ShipRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
		for (Head head : heads) {
			poseStack.pushPose();
			poseStack.translate(head.pos().getX(), head.pos().getY(), head.pos().getZ());
			submit(head, poseStack, collector);
			poseStack.popPose();
		}
	}

	/** Rotation du modèle droit vers la grille, autour du centre de la case principale. */
	static Quaternionf rotation(BlockState state) {
		Vector3d x = turn(state, 1, 0, 0);
		Vector3d y = turn(state, 0, 1, 0);
		Vector3d z = turn(state, 0, 0, 1);
		return new Quaternionf().setFromNormalized(new Matrix3f((float) x.x, (float) x.y, (float) x.z, (float) y.x, (float) y.y, (float) y.z,
			(float) z.x, (float) z.y, (float) z.z));
	}

	private static Vector3d turn(BlockState state, double x, double y, double z) {
		return FootprintBlock.orientation(state).rotation().transform(x, y, z, new Vector3d());
	}

	private static Identifier texture(String id, String suffix) {
		return CombatContent.id("textures/block/" + id + suffix + ".png");
	}

	private static void submit(Head head, PoseStack poseStack, SubmitNodeCollector collector) {
		String id = ((CombatBlock) head.state().getBlock()).id();
		ArmModel model = ArmModel.of(id);
		if (model.bones().isEmpty()) {
			return;
		}
		boolean damaged = BuildStage.of(head.state()) == BuildStage.DAMAGED;
		// Coupures de l'éclairage pendant l'extinction, puis noir complet.
		float down = head.down();
		boolean off = down > 0.12F && down < 0.2F || down > 0.32F && down < 0.44F || down >= 0.6F;
		Identifier skin = texture(id, off ? "_off" : damaged ? "_damaged" : "");
		Quaternionf rotation = rotation(head.state());
		float yaw = 0;
		float pitch = 0;
		if (head.aim() != null) {
			Vector3d local = new Quaternionf(rotation).conjugate().transform(new Vector3d(head.aim().x, head.aim().y, head.aim().z));
			yaw = (float) Math.atan2(-local.x, -local.z);
			pitch = (float) Math.asin(Math.clamp(local.y, -1, 1));
		}
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.mulPose(rotation);
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		PoseStack.Pose[] poses = new PoseStack.Pose[model.bones().size()];
		for (int i = 0; i < poses.length; i++) {
			ArmModel.Bone bone = model.bones().get(i);
			poseStack.pushPose();
			if (bone.parent() >= 0) {
				poseStack.last().set(poses[bone.parent()]);
			}
			float[] turn = bone.rotation().clone();
			float[] move = new float[3];
			float[] scale = {1, 1, 1};
			if (head.aim() == null || down > 0) {
				blend(model, "veille", head.idle(), i, turn, move, scale);
			}
			if (head.pose() != null) {
				blend(model, head.pose().clip(), head.pose().time(), i, turn, move, scale);
			}
			if (down > 0) {
				blend(model, DOWN, down, i, turn, move, scale);
			}
			if (bone.name().equals("lacet")) {
				turn[1] += (float) Math.toDegrees(yaw);
			} else if (bone.name().equals("tangage") && head.aim() != null) {
				turn[0] += (float) Math.toDegrees(pitch);
			}
			poseStack.translate(bone.pivot()[0] + move[0], bone.pivot()[1] + move[1], bone.pivot()[2] + move[2]);
			poseStack.mulPose(new Quaternionf().rotationZYX((float) Math.toRadians(turn[2]), (float) Math.toRadians(turn[1]), (float) Math.toRadians(turn[0])));
			poseStack.scale(scale[0], scale[1], scale[2]);
			poseStack.translate(-bone.pivot()[0], -bone.pivot()[1], -bone.pivot()[2]);
			poses[i] = poseStack.last().copy();
			poseStack.popPose();
		}
		int light = head.light();
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutCull(skin), (ignored, buffer) -> {
			for (int i = 0; i < poses.length; i++) {
				quads(poses[i], buffer, model.bones().get(i).skin(), model.bones().get(i).skinNormals(), light);
			}
		});
		if (!off && !damaged) {
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutCull(texture(id, "_glow")), (ignored, buffer) -> {
				for (int i = 0; i < poses.length; i++) {
					quads(poses[i], buffer, model.bones().get(i).glow(), model.bones().get(i).glowNormals(), FULL_LIGHT);
				}
			});
		}
		poseStack.popPose();
	}

	private static void blend(ArmModel model, String name, float time, int bone, float[] turn, float[] move, float[] scale) {
		ArmModel.Clip clip = model.clips().get(name);
		ArmModel.Track track = clip == null ? null : clip.tracks().get(bone);
		if (track == null) {
			return;
		}
		float[] r = ArmModel.sample(track.rotation(), time, 0);
		float[] p = ArmModel.sample(track.position(), time, 0);
		float[] s = ArmModel.sample(track.scale(), time, 1);
		for (int i = 0; i < 3; i++) {
			turn[i] += r[i];
			move[i] += p[i];
			scale[i] *= s[i];
		}
	}

	private static void quads(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, float[][] quads, float[][] normals, int light) {
		for (int i = 0; i < quads.length; i++) {
			float[] q = quads[i];
			float[] n = normals[i];
			for (int v = 0; v < 20; v += 5) {
				buffer.addVertex(pose, q[v], q[v + 1], q[v + 2]).setColor(0xFFFFFFFF).setUv(q[v + 3], q[v + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(light).setNormal(pose, n[0], n[1], n[2]);
			}
		}
	}

	// --- Posées au sol ------------------------------------------------------------------------------------------------------

	public static final class GroundState extends BlockEntityRenderState {
		private @Nullable Head head;
	}

	public static final class Ground<T extends BlockEntity> implements BlockEntityRenderer<T, GroundState> {
		@Override
		public GroundState createRenderState() {
			return new GroundState();
		}

		@Override
		public void extractRenderState(T block, GroundState state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
			BlockEntityRenderState.extractBase(block, state, breaking);
			BlockState found = block.getBlockState();
			state.head = block.getLevel() == null || !moving(found) ? null
				: head(-1, block.getBlockPos(), found, state.lightCoords, block.getLevel().getGameTime() + partialTicks);
		}

		@Override
		public void submit(GroundState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
			if (state.head != null) {
				ArmRenderer.submit(state.head, poseStack, collector);
			}
		}

		@Override
		public boolean shouldRenderOffScreen() {
			return true;
		}

		@Override
		public int getViewDistance() {
			return Math.min(128, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16);
		}
	}
}
