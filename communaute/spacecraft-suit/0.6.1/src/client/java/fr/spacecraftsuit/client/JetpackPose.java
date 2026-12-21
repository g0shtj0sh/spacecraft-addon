package fr.spacecraftsuit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.spacecraftsuit.SuitStatus;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Donne vie au vol en jetpack, avec ou sans scaphandre : le corps penche dans le sens du mouvement,
 * se balance doucement en vol stationnaire, les jambes pendent et les bras s'écartent pour l'équilibre.
 * Seulement de l'affichage : ni la vitesse, ni les commandes, ni la caméra ne changent.
 */
public final class JetpackPose {
	/**
	 * @param weight  part de la pose de vol, de 0 (au sol) à 1 (en vol)
	 * @param lean    inclinaison vers l'avant, en degrés
	 * @param bank    inclinaison vers la droite, en degrés
	 * @param thrust  force de poussée lissée, de 0 à 1
	 * @param climb   de -1 (descente rapide) à 1 (montée rapide)
	 * @param landing de 0 à 1 à l'approche du sol en descendant
	 * @param time    horloge du balancement, en secondes, décalée pour chaque joueur
	 */
	public record Pose(float weight, float lean, float bank, float thrust, float climb, float landing, float time) {
	}

	public static final RenderStateDataKey<Pose> KEY = RenderStateDataKey.create(() -> "spacecraft_suit:jetpack_pose");

	private static final float MAX_LEAN = 16.0F;
	private static final float MAX_LEAN_BACK = 10.0F;
	private static final float MAX_BANK = 11.0F;
	/** Vitesse verticale (blocs par tick) considérée comme rapide. */
	private static final float FAST_CLIMB = 0.35F;
	/** Hauteur à partir de laquelle on se prépare à se poser, en blocs. */
	private static final double LANDING_HEIGHT = 2.5;
	/** Hauteur du point autour duquel le corps penche : le centre du joueur, en blocs. */
	private static final float PIVOT = 0.9F;
	private static final Map<UUID, Smooth> SMOOTH = new HashMap<>();

	private JetpackPose() {
	}

	/** L'état qui évolue d'une image à l'autre pour un joueur. */
	private static final class Smooth {
		private float weight;
		private final Spring lean = new Spring();
		private final Spring bank = new Spring();
		private float thrust;
		private float climb;
		private float landing;
		/** Vitesses suivies en retard : l'écart avec la vitesse réelle, c'est l'accélération. */
		private float slowForward;
		private float slowRight;
		private float yaw = Float.NaN;
		private float turnRate;
		private long last = System.nanoTime();

		private static float toward(float value, float target, float seconds, float speed) {
			return value + (target - value) * (1.0F - (float) Math.exp(-seconds * speed));
		}
	}

	/** Ressort amorti : le corps suit la cible avec un petit dépassement, comme une vraie masse. */
	private static final class Spring {
		private static final float STIFFNESS = 7.0F;
		private static final float DAMPING = 0.6F;
		private float value;
		private float speed;

		void follow(float target, float seconds) {
			// Pas de temps courts pour rester stable même à bas nombre d'images par seconde.
			int steps = Math.max(1, (int) Math.ceil(seconds * 120.0F));
			float dt = seconds / steps;
			for (int i = 0; i < steps; i++) {
				float pull = STIFFNESS * STIFFNESS * (target - value) - 2.0F * DAMPING * STIFFNESS * speed;
				speed += pull * dt;
				value += speed * dt;
			}
		}
	}

	public static @Nullable Pose update(Player player, float partialTick, float bodyRot) {
		SuitStatus status = ClientLooks.status(player);
		boolean flying = status.jetFlying() && !player.isPassenger() && !player.isFallFlying() && !player.isSwimming() && !player.isSleeping();
		Smooth smooth = SMOOTH.get(player.getUUID());
		if (smooth == null) {
			if (!flying) {
				return null;
			}
			smooth = new Smooth();
			SMOOTH.put(player.getUUID(), smooth);
		}
		long now = System.nanoTime();
		float seconds = Math.min(0.1F, (now - smooth.last) / 1.0E9F);
		smooth.last = now;

		// Vitesse en blocs par tick, rapportée à l'orientation du corps.
		double dx = player.getX() - player.xo;
		double dy = player.getY() - player.yo;
		double dz = player.getZ() - player.zo;
		float yaw = bodyRot * Mth.DEG_TO_RAD;
		float forward = (float) (-dx * Mth.sin(yaw) + dz * Mth.cos(yaw));
		float right = (float) (-dx * Mth.cos(yaw) - dz * Mth.sin(yaw));
		smooth.slowForward = Smooth.toward(smooth.slowForward, forward, seconds, 3.0F);
		smooth.slowRight = Smooth.toward(smooth.slowRight, right, seconds, 3.0F);
		float accelForward = forward - smooth.slowForward;
		float accelRight = right - smooth.slowRight;

		// En tournant en pleine course, on se couche dans le virage.
		if (!Float.isNaN(smooth.yaw) && seconds > 0.0F) {
			float rate = Mth.wrapDegrees(bodyRot - smooth.yaw) / seconds;
			smooth.turnRate = Smooth.toward(smooth.turnRate, rate, seconds, 6.0F);
		}
		smooth.yaw = bodyRot;
		float turnBank = Mth.clamp(smooth.turnRate * Math.max(0.0F, forward) * 0.25F, -8.0F, 8.0F);

		smooth.climb = Smooth.toward(smooth.climb, flying ? Mth.clamp((float) dy / FAST_CLIMB, -1.0F, 1.0F) : 0.0F, seconds, 4.0F);
		float nearGround = flying && smooth.climb < -0.1F ? groundCloseness(player) : 0.0F;
		smooth.landing = Smooth.toward(smooth.landing, nearGround, seconds, 6.0F);

		// On penche dans le sens de la vitesse, et davantage quand on accélère ; en freinant, le corps se cabre.
		float lean = Mth.clamp(forward * 35.0F + accelForward * 60.0F, -MAX_LEAN_BACK, MAX_LEAN)
			- Math.max(0.0F, smooth.climb) * 3.0F - smooth.landing * 6.0F;
		float bank = Mth.clamp(right * 28.0F + accelRight * 45.0F + turnBank, -MAX_BANK, MAX_BANK);

		smooth.weight = Smooth.toward(smooth.weight, flying ? 1.0F : 0.0F, seconds, 6.0F);
		smooth.lean.follow(flying ? lean : 0.0F, seconds);
		smooth.bank.follow(flying ? bank : 0.0F, seconds);
		smooth.thrust = Smooth.toward(smooth.thrust, flying && status.thrusting() ? 1.0F : 0.0F, seconds, 5.0F);
		if (!flying && smooth.weight < 0.01F) {
			SMOOTH.remove(player.getUUID());
			return null;
		}
		float time = (player.tickCount + partialTick) / 20.0F + (player.getUUID().hashCode() & 63) * 0.37F;
		return new Pose(smooth.weight, smooth.lean.value, smooth.bank.value, smooth.thrust, smooth.climb, smooth.landing, time);
	}

	/** 0 loin du sol, 1 pieds presque posés. */
	private static float groundCloseness(Player player) {
		Vec3 feet = player.position();
		HitResult hit = player.level().clip(new ClipContext(feet, feet.add(0.0, -LANDING_HEIGHT, 0.0),
			ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (hit.getType() == HitResult.Type.MISS) {
			return 0.0F;
		}
		return (float) (1.0 - feet.distanceTo(hit.getLocation()) / LANDING_HEIGHT);
	}

	static void reset() {
		SMOOTH.clear();
	}

	/** Penche tout le corps autour de son centre ; appelé après l'orientation du joueur. */
	public static void rotate(Pose pose, PoseStack poseStack, float scale) {
		float w = pose.weight;
		// Léger balancement en vol stationnaire, qui s'efface dès qu'on se déplace.
		float calm = (1.0F - Math.min(1.0F, Math.abs(pose.lean) / MAX_LEAN)) * (1.0F - Math.abs(pose.climb) * 0.7F) * (1.0F - pose.landing);
		float swayPitch = Mth.sin(pose.time * Mth.TWO_PI * 0.42F) * 1.6F * calm;
		float swayRoll = Mth.sin(pose.time * Mth.TWO_PI * 0.29F + 1.3F) * 2.4F * calm;
		float bob = Mth.sin(pose.time * Mth.TWO_PI * 0.5F) * 0.025F * calm * w;
		float pivot = PIVOT * scale;
		// Ici l'avant du joueur est vers -z et sa droite vers +x : pencher en avant et à droite, ce sont des angles négatifs.
		poseStack.translate(0.0F, pivot + bob, 0.0F);
		poseStack.mulPose(Axis.XP.rotationDegrees(-(pose.lean + swayPitch) * w));
		poseStack.mulPose(Axis.ZP.rotationDegrees(-(pose.bank + swayRoll) * w));
		poseStack.translate(0.0F, -pivot, 0.0F);
	}

	/**
	 * Jambes et bras selon le vol : en montée, le corps s'étire, jambes serrées ;
	 * en descente, bras et jambes s'écartent pour l'équilibre ; près du sol, les jambes se tendent vers l'avant pour se poser.
	 */
	public static void pose(HumanoidModel<?> model, HumanoidRenderState state, Pose pose) {
		float w = pose.weight;
		float leanRad = pose.lean * Mth.DEG_TO_RAD;
		float bankRad = pose.bank * Mth.DEG_TO_RAD;
		float up = Math.max(0.0F, pose.climb);
		float down = Math.max(0.0F, -pose.climb);
		float land = pose.landing;
		float loose = (1.0F - pose.thrust * 0.6F) * (1.0F - up * 0.8F) * (1.0F - land);
		float kick = Mth.sin(pose.time * 1.9F) * 0.13F * loose;

		float rightX = Mth.lerp(up, 0.10F, 0.04F) - 0.12F * down;
		float leftX = Mth.lerp(up, 0.22F * loose, 0.05F) - 0.04F * down;
		float spread = Mth.lerp(up, 0.05F + 0.06F * loose, 0.015F) + 0.10F * down;
		rightX = Mth.lerp(land, rightX, -0.20F);
		leftX = Mth.lerp(land, leftX, -0.14F);
		spread = Mth.lerp(land, spread, 0.09F);
		setLeg(model.rightLeg, w, rightX + leanRad * 0.6F + kick, spread);
		setLeg(model.leftLeg, w, leftX + leanRad * 0.6F - kick, -spread);

		float arms = 0.12F + Mth.sin(pose.time * 1.3F) * 0.025F - 0.06F * up + 0.38F * down + 0.15F * land;
		model.rightArm.zRot += arms * w;
		model.leftArm.zRot -= arms * w;
		// Seules les mains vides suivent le vol : un objet tenu garde la pose de Minecraft.
		float trail = 0.08F + leanRad * 0.8F + 0.12F * up - 0.15F * land;
		boolean striking = state.attackTime > 0.0F;
		if (state.rightArmPose == HumanoidModel.ArmPose.EMPTY && !(striking && state.attackArm == HumanoidArm.RIGHT)) {
			model.rightArm.xRot = Mth.lerp(w, model.rightArm.xRot, trail);
		}
		if (state.leftArmPose == HumanoidModel.ArmPose.EMPTY && !(striking && state.attackArm == HumanoidArm.LEFT)) {
			model.leftArm.xRot = Mth.lerp(w, model.leftArm.xRot, trail);
		}

		// Le corps penche, pas le regard.
		model.head.xRot -= leanRad * w;
		model.head.zRot += bankRad * w * 0.7F;
	}

	private static void setLeg(ModelPart leg, float w, float xRot, float zRot) {
		leg.xRot = Mth.lerp(w, leg.xRot, xRot);
		leg.yRot = Mth.lerp(w, leg.yRot, 0.0F);
		leg.zRot = Mth.lerp(w, leg.zRot, zRot);
	}
}
