package fr.spacedeco.client;

import com.spacecraft.ship.math.ShipTransform;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ce qui bouge sur le voile : au repos, un reflet lent (une image qui glisse, presque gratuite) ; quand on le touche, des ondes
 * qui s'éteignent au bout de quelques blocs, et un léger brouillage juste autour de l'endroit où l'on traverse.
 */
final class VeilWaves {
	/** Cases par bloc : deux pixels de texture chacune. */
	private static final int CELLS = 8;
	private static final double STEP = 1.0 / CELLS;
	/** Vitesse et durée d'une onde, en blocs par tick et en ticks. */
	private static final double SPEED = 0.32;
	private static final double LIFE = 22.0;
	/** Jusqu'où une onde se voit autour de la silhouette, en blocs, et longueur de sa traîne. */
	private static final double REACH = 4.5;
	private static final double TRAIL = 1.8;
	/** Le brouillage : vitesse du nettoyage, durée et portée. */
	private static final double CLEAN_SPEED = 0.12;
	private static final double CLEAN_LIFE = 14.0;
	private static final double CLEAN_REACH = 1.6;
	/** Durée du passage à l'écran, en première personne. */
	private static final double SCREEN_LIFE = 11.0;
	private static final double SEE_DISTANCE = 96.0;
	/** Écart avec le voile, pour ne pas se mélanger avec lui. */
	static final double LIFT = 0.03;
	private static final int MAX_WAVES = 32;

	/** Une onde partie du rectangle (cu, cv, hu, hv) du voile. {@code clean} : on vient de traverser à cet endroit. */
	private record Wave(FieldPanels.Key panel, long start, double cu, double cv, double hu, double hv, double round, double power, boolean clean) {
		double distance(double u, double v) {
			double x = Math.abs(u - cu) - hu + round;
			double y = Math.abs(v - cv) - hv + round;
			if (x <= 0.0 || y <= 0.0) {
				return Math.max(x, y) - round;
			}
			return Math.sqrt(x * x + y * y) - round;
		}
	}

	private static final List<Wave> WAVES = new ArrayList<>();
	private static double screenStart = -1000.0;

	private VeilWaves() {
	}

	static void clear() {
		WAVES.clear();
		screenStart = -1000.0;
	}

	static void tick(long now) {
		WAVES.removeIf(wave -> now - wave.start > LIFE || now < wave.start);
	}

	static void add(FieldPanels.Panel panel, long now, double[] from, double power, boolean clean) {
		if (WAVES.size() < MAX_WAVES) {
			WAVES.add(new Wave(panel.key, now, from[0], from[1], from[2], from[3], Math.min(from[2], from[3]) * 0.7, power, clean));
		}
	}

	// ---------------------------------------------------------------- dans le monde

	static void collect(LevelRenderContext context, List<FieldPanels.Panel> panels, Vec3 camera, float partial, double now) {
		for (FieldPanels.Panel panel : panels) {
			ShipTransform pose = panel.ship() == null ? null : CrossingEffect.renderPose(panel.ship(), partial);
			Vec3 eye = pose == null ? camera : pose.toLocal(camera);
			passed(panel, panel.eye, eye, now);
			panel.eye = eye;
			double far = Math.sqrt(panel.box().distanceToSqr(eye));
			if (far >= SEE_DISTANCE) {
				continue;
			}
			double fade = Math.min(1.0, (SEE_DISTANCE - far) / 32.0);
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FieldLight.REST,
				(matrix, buffer) -> rest(panel, new VeilPainter(matrix, buffer, panel, pose, camera, eye, LIFT), now, fade));
			List<Wave> waves = null;
			boolean clean = false;
			for (Wave wave : WAVES) {
				if (wave.panel.equals(panel.key)) {
					waves = waves == null ? new ArrayList<>() : waves;
					waves.add(wave);
					clean |= wave.clean && now - wave.start < CLEAN_LIFE;
				}
			}
			if (waves == null) {
				continue;
			}
			List<Wave> active = waves;
			if (clean) {
				context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FieldLight.STATIC,
					(matrix, buffer) -> scramble(panel, active, new VeilPainter(matrix, buffer, panel, pose, camera, eye, LIFT), now));
			}
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FieldLight.TYPE,
				(matrix, buffer) -> rings(panel, active, new VeilPainter(matrix, buffer, panel, pose, camera, eye, LIFT * 2.0), now));
		}
	}

	/** Le regard vient-il de passer à travers ce voile ? */
	private static void passed(FieldPanels.Panel panel, Vec3 before, Vec3 eye, double now) {
		if (before == null) {
			return;
		}
		double a = before.get(panel.axis()) - panel.plane;
		double b = eye.get(panel.axis()) - panel.plane;
		if (a > 0.0 != b > 0.0 && before.distanceToSqr(eye) < 64.0 && panel.cells().contains(BlockPos.containing(before.lerp(eye, a / (a - b))).asLong())) {
			screenStart = now;
		}
	}

	/** Le voile au repos : deux images qui glissent case par case, sur quelques grands rectangles. */
	private static void rest(FieldPanels.Panel panel, VeilPainter painter, double now, double fade) {
		int beat = (int) Math.floorMod((long) Math.floor(now / 4.0), 128L * 6L);
		float scale = 1.0F / 16.0F;
		int color = (int) (20.0 * fade) << 24 | 0x5CCBFF;
		int[] rects = panel.rects;
		for (int i = 0; i < rects.length; i += 4) {
			painter.image(rects[i], rects[i + 1], rects[i + 2], rects[i + 3], beat / 128.0F, -(beat / 2) / 128.0F, scale, color);
			painter.image(rects[i], rects[i + 1], rects[i + 2], rects[i + 3], 47.0F / 128.0F - (beat / 3) / 128.0F, 71.0F / 128.0F - (beat / 2) / 128.0F, scale, color);
		}
	}

	private static void rings(FieldPanels.Panel panel, List<Wave> waves, VeilPainter painter, double now) {
		int quick = (int) Math.floor(now / 2.0);
		for (Wave wave : waves) {
			double age = now - wave.start;
			double front = age * SPEED;
			double power = wave.power * (1.0 - age / LIFE * 0.5);
			double reach = Math.min(REACH, front + 0.5);
			int toU = (int) Math.floor(wave.cu + wave.hu + reach);
			int toV = (int) Math.floor(wave.cv + wave.hv + reach);
			for (int bv = (int) Math.floor(wave.cv - wave.hv - reach); bv <= toV; bv++) {
				for (int bu = (int) Math.floor(wave.cu - wave.hu - reach); bu <= toU; bu++) {
					// Seulement les blocs que l'onde ou sa traîne touchent en ce moment.
					double middle = wave.distance(bu + 0.5, bv + 0.5);
					if (middle - 0.75 > reach || middle + 0.75 < Math.max(0.0, front - TRAIL) || !panel.has(bu, bv)) {
						continue;
					}
					for (int i = 0; i < CELLS * CELLS; i++) {
						int gu = bu * CELLS + i % CELLS;
						int gv = bv * CELLS + i / CELLS;
						double u = gu * STEP;
						double v = gv * STEP;
						double d = wave.distance(u + STEP / 2.0, v + STEP / 2.0);
						double behind = front - d;
						if (d <= 0.0 || d >= REACH || behind < -0.5 || behind > TRAIL) {
							continue;
						}
						double fade = power * (1.0 - d / REACH);
						double glow = 0.55 * fade * (1.0 - smooth(0.05, 0.42, Math.abs(behind - (noise(gu, gv, 0) - 0.5) * STEP)));
						if (behind > 0.0 && noise(gu, gv, quick) > 0.93) {
							glow += fade * 0.3 * (1.0 - behind / TRAIL);
						}
						if (glow > 0.02) {
							painter.rect(u + 0.006, v + 0.006, u + STEP - 0.006, v + STEP - 0.006, VeilPainter.light(glow));
						}
					}
				}
			}
		}
	}

	/** Le brouillage : cases bleues ou blanches qui changent, avec un bord effiloché, juste autour du passage. */
	private static void scramble(FieldPanels.Panel panel, List<Wave> waves, VeilPainter painter, double now) {
		int beat = (int) Math.floor(now / 2.0);
		for (Wave wave : waves) {
			double age = now - wave.start;
			if (!wave.clean || age < 0.0 || age >= CLEAN_LIFE) {
				continue;
			}
			double from = age * CLEAN_SPEED;
			int toU = (int) Math.floor(wave.cu + wave.hu + CLEAN_REACH);
			int toV = (int) Math.floor(wave.cv + wave.hv + CLEAN_REACH);
			for (int bv = (int) Math.floor(wave.cv - wave.hv - CLEAN_REACH); bv <= toV; bv++) {
				for (int bu = (int) Math.floor(wave.cu - wave.hu - CLEAN_REACH); bu <= toU; bu++) {
					double middle = wave.distance(bu + 0.5, bv + 0.5);
					if (middle - 0.75 > CLEAN_REACH || middle + 0.75 < from || !panel.has(bu, bv)) {
						continue;
					}
					for (int i = 0; i < CELLS * CELLS; i++) {
						int gu = bu * CELLS + i % CELLS;
						int gv = bv * CELLS + i / CELLS;
						double u = gu * STEP;
						double v = gv * STEP;
						double d = wave.distance(u + STEP / 2.0, v + STEP / 2.0);
						if (d > 0.0 && d >= from && noise(gu, gv, 0) > d / CLEAN_REACH) {
							double cover = (1.0 - age / CLEAN_LIFE) * (1.0 - d / CLEAN_REACH * 0.6);
							painter.rect(u + 0.005, v + 0.005, u + STEP - 0.005, v + STEP - 0.005, color(gu, gv, beat, 0.42 * cover));
						}
					}
				}
			}
		}
	}

	private static int color(int gu, int gv, int beat, double alpha) {
		boolean jump = noise(gv, 7, beat) > 0.84;
		double flicker = noise(jump ? gu + (int) (noise(gv, 11, beat) * 9.0) : gu, gv, beat);
		int rgb = flicker > 0.96 ? 0xE6F6FF : flicker > 0.6 ? jump ? 0x8FA6F0 : 0x4FB6E0 : 0x14304A;
		return (int) (255.0 * Math.clamp(alpha * (flicker > 0.6 ? 1.2 : 0.8), 0.0, 1.0)) << 24 | rgb;
	}

	static double smooth(double from, double to, double x) {
		double t = Math.clamp((x - from) / (to - from), 0.0, 1.0);
		return t * t * (3.0 - 2.0 * t);
	}

	/** Hasard fixe par case et par instant, entre 0 et 1. */
	static double noise(int u, int v, int t) {
		int h = u * 374761393 + v * 668265263 + t * 1274126177;
		h = (h ^ h >>> 13) * 1103515245;
		return ((h ^ h >>> 16) & 0xFFFF) / 65536.0;
	}

	// ---------------------------------------------------------------- à l'écran

	/** Quand le regard passe à travers le voile : une onde part du centre de l'écran vers les bords. */
	static void screen(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			return;
		}
		double now = minecraft.level.getGameTime() + delta.getGameTimeDeltaPartialTick(true);
		double life = (now - screenStart) / SCREEN_LIFE;
		if (life < 0.0 || life >= 1.0) {
			return;
		}
		int size = Math.max(4, g.guiHeight() / 36);
		int columns = g.guiWidth() / size + 1;
		int rows = g.guiHeight() / size + 1;
		double corner = Math.hypot(g.guiWidth(), g.guiHeight()) / 2.0;
		double front = 0.2 + life;
		int beat = (int) Math.floor(now / 2.0);
		for (int y = 0; y < rows; y++) {
			double dy = (y + 0.5) * size - g.guiHeight() / 2.0;
			for (int x = 0; x < columns; x++) {
				double dx = (x + 0.5) * size - g.guiWidth() / 2.0;
				double r = Math.sqrt(dx * dx + dy * dy) / corner;
				if (r > front + 0.16 || r < front - 0.35) {
					continue;
				}
				double off = Math.abs(r - front + (noise(x, y, 3) - 0.5) * 0.05);
				double light = (1.0 - smooth(0.02, 0.13, off)) * 0.34 + (r < front && noise(x, y, beat) > 0.95 ? 0.2 : 0.0);
				int alpha = (int) (255.0 * light * (1.0 - life * 0.7) * smooth(0.1, 0.45, r));
				if (alpha > 4) {
					g.fill(x * size, y * size, x * size + size - 1, y * size + size - 1, alpha << 24 | 0x8FDCFF);
				}
			}
		}
	}

	/** Centre et demi-côtés de la boîte d'un passant, dans le plan du voile. */
	static double[] footprint(FieldPanels.Panel panel, AABB box) {
		Direction.Axis u = panel.uAxis;
		Direction.Axis v = panel.vAxis;
		return new double[] {(box.min(u) + box.max(u)) / 2.0, (box.min(v) + box.max(v)) / 2.0, (box.max(u) - box.min(u)) / 2.0, (box.max(v) - box.min(v)) / 2.0};
	}
}
