package fr.spacebuilder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.BuildStage;
import fr.spacebuilder.CrafterStatus;
import fr.spacebuilder.ShipCrafterBlockEntity;
import fr.spacebuilder.SpaceBuilder;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Le bras mécanique : tourelle, épaule, coude avec son vérin, poignet et pince à souder. */
final class ShipCrafterRenderer implements BlockEntityRenderer<ShipCrafterBlockEntity, ShipCrafterRenderer.State> {
	private static final Identifier TEXTURE = SpaceBuilder.id("textures/entity/ship_crafter_arm.png");
	private static final int WHITE = 0xFFFFFFFF;
	private static final int CYAN = 0x35C8F5, AMBER = 0xFFB62E, GREEN = 0x58E070, RED = 0xFF4B3A;
	private static final Map<ShipCrafterBlockEntity, ArmMotion> MOTIONS = new WeakHashMap<>();

	static final class State extends BlockEntityRenderState {
		private boolean built;
		private final Matrix4f base = new Matrix4f();
		private float yaw, upper, fore, wrist, spin, grip, beam, beamLength, time;
		private int beamColor, lamp;
	}

	ShipCrafterRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(ShipCrafterBlockEntity crafter, State state, float partialTicks, Vec3 camera,
			ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(crafter, state, partialTicks, camera, breaking);
		BuildStage stage = BuildStage.of(crafter.getBlockState());
		state.built = crafter.getLevel() != null && (stage == BuildStage.COMPLETE || stage == BuildStage.DAMAGED);
		if (!state.built) {
			return;
		}
		ShapeOrientation orientation = FootprintBlock.orientation(crafter.getBlockState());
		Vector3f up = axis(orientation.up()), back = axis(orientation.north()).negate();
		Vector3f right = up.cross(back, new Vector3f());
		// Repère du bras : au centre du socle, posé dessus.
		state.base.identity().translate(0.5F, 0.5F, 0.5F)
			.mul(new Matrix4f(right.x, right.y, right.z, 0, up.x, up.y, up.z, 0, back.x, back.y, back.z, 0, 0, 0, 0, 1))
			.translate(0.5F, 0.5F, 0.5F);
		state.lightCoords = LightCoordsUtil.getLightCoords(crafter.getLevel(), crafter.getBlockPos().relative(orientation.up()));
		CrafterStatus status = crafter.status();
		Vector3f target = null;
		BlockPos at = crafter.target();
		if (at != null && status == CrafterStatus.BUILDING) {
			BlockPos home = crafter.getBlockPos();
			target = new Matrix4f(state.base).invert().transformPosition(
				new Vector3f(at.getX() - home.getX() + 0.5F, at.getY() - home.getY() + 0.5F, at.getZ() - home.getZ() + 0.5F));
		}
		state.time = (float) ((crafter.getLevel().getGameTime() % 240000L + partialTicks) / 20.0);
		ArmMotion motion = MOTIONS.computeIfAbsent(crafter, key -> new ArmMotion());
		motion.update(state.time, target, crafter.isRunning());
		state.yaw = motion.yaw;
		state.upper = motion.upper;
		state.fore = motion.fore;
		state.wrist = motion.wrist;
		state.spin = motion.spin;
		state.grip = motion.grip;
		state.beam = motion.beam;
		state.beamLength = motion.beamLength;
		state.beamColor = crafter.step() == 0 ? CYAN : AMBER;
		boolean blink = state.time % 1.0F < 0.55F;
		state.lamp = status == CrafterStatus.BUILDING ? state.beamColor
			: status == CrafterStatus.DONE || status == CrafterStatus.READY ? GREEN
			: crafter.isRunning() && status.bad() ? (blink ? RED : 0x4A1510) : 0x3A4048;
	}

	private static Vector3f axis(Direction direction) {
		return new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ());
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!state.built) {
			return;
		}
		ArmMesh body = new ArmMesh();
		ArmMesh glow = new ArmMesh();
		build(state, body, glow);
		int light = state.lightCoords;
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TEXTURE), (pose, buffer) -> body.emit(pose, buffer, light));
		collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(TEXTURE),
			(pose, buffer) -> glow.emit(pose, buffer, LightCoordsUtil.FULL_BRIGHT));
	}

	private static void build(State s, ArmMesh m, ArmMesh glow) {
		// Tourelle : un disque en trois épaisseurs, deux joues, le moteur derrière.
		Matrix4f turret = new Matrix4f(s.base).rotateY(s.yaw);
		m.box(turret, -7, 0, -4, 7, 2.8, 4, ArmMesh.STEEL, WHITE);
		m.box(turret, -4, 0, -7, 4, 2.9, 7, ArmMesh.STEEL, WHITE);
		m.box(turret, -6, 0, -6, 6, 3, 6, ArmMesh.STEEL, WHITE);
		m.box(turret, -5, 3, -5, 5, 4.6, 5, ArmMesh.HAZARD, WHITE);
		for (int side = -1; side <= 1; side += 2) {
			double a = side < 0 ? -5.4 : 3.4;
			m.box(turret, -3.6, 4.6, a, 3.6, 12.4, a + 2, ArmMesh.AMBER, WHITE);
			m.box(turret, -2, 7, side < 0 ? -6 : 5.4, 2, 11, side < 0 ? -5.4 : 6, ArmMesh.JOINT, WHITE);
		}
		m.box(turret, -10, 3.4, -3, -4, 9.4, 3, ArmMesh.DARK, WHITE);
		m.box(turret, -9, 9.4, -2, -5, 10.4, 2, ArmMesh.STEEL, WHITE);
		glow.box(turret, -7.7, 10.4, -0.8, -6.1, 11.6, 0.8, ArmMesh.GLOW, 0xFF000000 | s.lamp);

		// Bras : deux longerons ambre et une âme sombre.
		Matrix4f plane = new Matrix4f(turret).translate(0, ArmMotion.SHOULDER_Y, 0);
		Matrix4f upper = new Matrix4f(plane).rotateZ(s.upper);
		m.box(upper, -3, -3, -3.2, 3, 3, 3.2, ArmMesh.JOINT, WHITE);
		m.box(upper, 0, -2.3, -2.9, 26, 2.3, -1.4, ArmMesh.AMBER, WHITE);
		m.box(upper, 0, -2.3, 1.4, 26, 2.3, 2.9, ArmMesh.AMBER, WHITE);
		m.box(upper, 3, -1.5, -1.4, 22, 1.5, 1.4, ArmMesh.STEEL, WHITE);
		m.box(upper, 8, -2.7, -3.2, 10, 2.7, 3.2, ArmMesh.STEEL, WHITE);
		m.box(upper, 16, -2.7, -3.2, 18, 2.7, 3.2, ArmMesh.STEEL, WHITE);

		// Avant-bras, avec le levier que pousse le vérin.
		Matrix4f fore = new Matrix4f(plane)
			.translate(ArmMotion.UPPER * (float) Math.cos(s.upper), ArmMotion.UPPER * (float) Math.sin(s.upper), 0).rotateZ(s.fore);
		m.box(fore, -2.8, -2.8, -3.4, 2.8, 2.8, 3.4, ArmMesh.JOINT, WHITE);
		m.box(fore, -6, -1.3, -1.2, 0, 1.6, 1.2, ArmMesh.STEEL, WHITE);
		m.box(fore, 0, -1.9, -1.9, 21, 1.9, 1.9, ArmMesh.STEEL, WHITE);
		m.box(fore, 11, -2.3, -2.3, 15, 2.3, 2.3, ArmMesh.HAZARD, WHITE);
		m.box(fore, 2, 1.9, -0.9, 19, 3, 0.9, ArmMesh.CABLE, WHITE);
		m.box(fore, 4, 1.8, -1.3, 5.4, 3.4, 1.3, ArmMesh.AMBER, WHITE);
		m.box(fore, 16.5, 1.8, -1.3, 17.9, 3.4, 1.3, ArmMesh.AMBER, WHITE);
		piston(plane, m, s);

		// Poignet et pince à souder.
		Matrix4f wrist = new Matrix4f(fore).translate(ArmMotion.FORE, 0, 0).rotateZ(s.wrist - s.fore);
		m.box(wrist, -2.3, -2.3, -2.5, 2.3, 2.3, 2.5, ArmMesh.JOINT, WHITE);
		m.box(wrist, 2, -1.3, -1.3, 5, 1.3, 1.3, ArmMesh.CHROME, WHITE);
		Matrix4f head = new Matrix4f(wrist).rotateX(s.spin);
		m.box(head, 4.6, -2.4, -2.4, 6.4, 2.4, 2.4, ArmMesh.DARK, WHITE);
		m.box(head, 6.4, -0.9, -0.9, 9.6, 0.9, 0.9, ArmMesh.CHROME, WHITE);
		for (int i = 0; i < 3; i++) {
			Matrix4f finger = new Matrix4f(head).rotateX((float) (Math.PI * 2.0 / 3.0 * i)).translate(5.5F / 16, 2.0F / 16, 0).rotateZ(s.grip * 0.45F);
			m.box(finger, 0, -0.5, -0.8, 4.4, 0.7, 0.8, ArmMesh.AMBER, WHITE);
			Matrix4f tip = finger.translate(4.2F / 16, 0.1F / 16, 0).rotateZ(-0.75F);
			m.box(tip, 0, -0.5, -0.6, 2.8, 0.4, 0.6, ArmMesh.STEEL, WHITE);
		}
		int hot = s.beam > 0.05F ? s.beamColor : 0x2C6F86;
		glow.box(wrist, 9.6, -0.6, -0.6, 10.8, 0.6, 0.6, ArmMesh.GLOW, 0xFF000000 | hot);
		if (s.beam > 0.03F) {
			float flicker = 0.8F + 0.2F * (float) Math.sin(s.time * 47.0F) * (float) Math.sin(s.time * 31.0F);
			double end = 11 + s.beamLength * 16.0;
			double thin = 0.36 * flicker, wide = 0.95 * flicker;
			Matrix4f roll = new Matrix4f(wrist).rotateX(s.time * 5.0F);
			glow.box(roll, 10.8, -wide, -wide, end, wide, wide, ArmMesh.GLOW, alpha(s.beam * 0.38F) | s.beamColor);
			glow.box(roll, 10.8, -thin, -thin, end, thin, thin, ArmMesh.GLOW, alpha(s.beam) | 0xF4FCFF);
			double spot = 1.6 + 0.7 * flicker;
			glow.box(new Matrix4f(roll).translate((float) (end / 16.0), 0, 0).rotateY(s.time * 3.0F), -spot, -spot, -spot, spot, spot, spot,
				ArmMesh.GLOW, alpha(s.beam * 0.45F) | s.beamColor);
		}
	}

	/** Le vérin du coude : il s'allonge vraiment quand l'avant-bras se plie. */
	private static void piston(Matrix4f plane, ArmMesh m, State s) {
		double ax = 5 * Math.cos(s.upper) - 4.4 * Math.sin(s.upper), ay = 5 * Math.sin(s.upper) + 4.4 * Math.cos(s.upper);
		double ex = ArmMotion.UPPER * 16 * Math.cos(s.upper), ey = ArmMotion.UPPER * 16 * Math.sin(s.upper);
		double bx = ex - 5 * Math.cos(s.fore) - 0.6 * Math.sin(s.fore), by = ey - 5 * Math.sin(s.fore) + 0.6 * Math.cos(s.fore);
		double length = Math.hypot(bx - ax, by - ay);
		Matrix4f line = new Matrix4f(plane).translate((float) (ax / 16), (float) (ay / 16), 0).rotateZ((float) Math.atan2(by - ay, bx - ax));
		m.box(line, 0, -1.4, -1.2, 11, 1.2, 1.2, ArmMesh.DARK, WHITE);
		m.box(line, 9.6, -1.7, -1.5, 11.4, 1.5, 1.5, ArmMesh.AMBER, WHITE);
		m.box(line, 11, -0.6, -0.6, Math.max(11.5, length), 0.6, 0.6, ArmMesh.CHROME, WHITE);
	}

	private static int alpha(float value) {
		return Math.clamp((int) (value * 255.0F), 0, 255) << 24;
	}

	/** Le bras dépasse largement du socle. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 96;
	}
}
