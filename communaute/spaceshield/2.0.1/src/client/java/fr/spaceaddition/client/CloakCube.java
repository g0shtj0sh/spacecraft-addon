package fr.spaceaddition.client;

import com.spacecraft.ship.math.ShipTransform;
import fr.spaceaddition.cloak.CloakBlockEntity.Phase;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Le cube du générateur : vingt-sept petits morceaux. Réunis, il est prêt ; quand le vaisseau disparaît ils s'écartent, et s'éteignent un
 * à un avec le temps qui reste. En se rechargeant, ils reviennent un à un.
 */
final class CloakCube {
	private static final int COUNT = 27;
	/** Pas et taille d'un morceau, et hauteur du cube dans le bloc. Mesures de art/camouflage.py. */
	private static final float STEP = 2.1F / 16, SIZE = 1.9F / 16, RISE = 1.0F / 16;
	private static final float[] SHADE = {0.80F, 0.80F, 0.55F, 1.0F, 0.90F, 0.90F};

	private final float[] out = new float[COUNT], glow = new float[COUNT], size = new float[COUNT];
	private final CloakMesh mesh = new CloakMesh();
	private static final Vector3f[] AXIS = {new Vector3f(), new Vector3f(), new Vector3f()};
	private final Quaternionf whole = new Quaternionf(), own = new Quaternionf(), ship = new Quaternionf();
	private final Vector3f at = new Vector3f(), from = new Vector3f();
	private double angle, spin;
	private boolean started;

	void draw(LevelRenderContext context, Phase phase, double charge, BlockPos pos, ShipTransform pose, Vec3 camera, double time, double dt) {
		double goal = switch (phase) {
			case CLOAKED -> 2.4;
			case SEEN -> 6.0;
			case RECHARGING -> 1.0;
			case READY -> 0.55;
			default -> 0.12;
		};
		spin += (goal - spin) * (1 - Math.exp(-dt * 2));
		angle += spin * dt;
		float ease = started ? (float) (1 - Math.exp(-dt * 5)) : 1;
		started = true;
		int full = (int) Math.ceil(charge * COUNT - 0.02);
		float open = 0;
		for (int i = 0; i < COUNT; i++) {
			boolean lit = i < full;
			float away, light, wide;
			if (phase.on()) {
				away = lit ? 1 : 1.4F;
				light = phase == Phase.SEEN ? (CloakRender.hash(i, (int) (time * 12), 5) & 1) : 1;
				wide = lit ? 0.85F : 0;
			} else {
				away = lit ? 0 : 0.75F;
				light = lit ? 1 : 0.22F;
				wide = lit ? 1 : 0.62F;
				if (phase == Phase.STARVED) {
					light *= (int) (time * 7) % 5 == 0 ? 0.8F : 0.35F;
				}
			}
			out[i] += (away - out[i]) * ease;
			glow[i] += (light - glow[i]) * ease;
			size[i] += (wide - size[i]) * ease;
			open += out[i] / COUNT;
		}
		whole.rotationYXZ((float) angle, open * 0.5F * Mth.sin((float) angle * 0.7F), 0);
		ship.set(pose.rotation());
		Vec3 heart = pose.toWorld(Vec3.atCenterOf(pos)).subtract(camera);
		from.set(0, RISE + (float) Math.sin(time * 1.7) * 0.25F / 16, 0).rotate(ship).add((float) heart.x, (float) heart.y, (float) heart.z);
		whole.premul(ship);
		mesh.clear();
		boolean closed = open < 0.004F;
		if (closed) {
			// Tous réunis : un seul cube sombre bouche les fentes, et les faces collées ne servent à rien.
			box(from, whole, STEP + SIZE / 2 - 0.35F / 16, 0.16F, 0, 0);
		}
		for (int i = 0; i < COUNT; i++) {
			if (size[i] < 0.03F) {
				continue;
			}
			float spread = STEP * (1 + out[i] * 0.95F);
			int a = i % 3 - 1, b = i / 3 % 3 - 1, layer = i / 9 - 1;
			at.set(a * spread, layer * spread, b * spread).rotate(whole).add(from);
			own.set(whole);
			if (!closed) {
				own.rotateY(out[i] * (float) (angle * (i % 2 == 0 ? 1.3 : -1.1) + i)).rotateX(out[i] * i);
			}
			// Deux dessins côte à côte : éteint, puis allumé.
			box(at, own, SIZE * size[i] / 2, 0.25F + 0.75F * glow[i], glow[i] > 0.5F ? 4 : 0, closed ? 1 << a + 1 | 8 << layer + 1 | 64 << b + 1 : 0);
		}
		if (!mesh.isEmpty()) {
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), CloakMesh.CORE, mesh::emit);
		}
	}

	/**
	 * Un petit cube autour de {@code middle}, vu de la caméra : trois faces au plus, les autres lui tournent le dos.
	 * {@code only} : sa place dans le grand cube quand ils se touchent, un bit par axe et par rang ; 0 pour montrer toutes ses faces.
	 */
	private void box(Vector3f middle, Quaternionf turn, float half, float light, int sheet, int only) {
		AXIS[0].set(half, 0, 0).rotate(turn);
		AXIS[1].set(0, half, 0).rotate(turn);
		AXIS[2].set(0, 0, half).rotate(turn);
		for (int k = 0; k < 3; k++) {
			Vector3f n = AXIS[k];
			float toward = n.dot(middle), size = n.lengthSquared();
			int sign = toward < -size ? 1 : toward > size ? -1 : 0;
			if (sign == 0 || only != 0 && (only >> k * 3 & (sign > 0 ? 4 : 1)) == 0) {
				continue;
			}
			Vector3f p = AXIS[k == 0 ? 1 : 0], q = AXIS[k == 2 ? 1 : 2];
			int level = (int) (255 * Math.min(1, light * SHADE[k * 2 + (sign + 1) / 2])), tint = 0xFF000000 | level << 16 | level << 8 | level;
			for (int c = 0; c < 4; c++) {
				int a = c == 1 || c == 2 ? 1 : -1, b = c >= 2 ? 1 : -1;
				mesh.vertex(middle.x + n.x * sign + p.x * a + q.x * b, middle.y + n.y * sign + p.y * a + q.y * b, middle.z + n.z * sign + p.z * a + q.z * b,
					(sheet + (a + 1) * 2) / CloakMesh.CORES_W, ((b + 1) * 2) / CloakMesh.CORES_H, tint);
			}
		}
	}
}
