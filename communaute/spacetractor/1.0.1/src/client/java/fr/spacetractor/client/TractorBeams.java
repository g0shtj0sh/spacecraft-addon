package fr.spacetractor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import fr.spacetractor.TractorBlock;
import fr.spacetractor.TractorPayloads;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Les ondes des rayons tracteurs, violettes quand ils attirent et bleues quand ils repoussent : elles courent le long du rayon et enveloppent le vaisseau tenu. */
final class TractorBeams {
	private static final double SEE_DISTANCE = 128.0;
	/** Côté d'un pixel de l'onde, en blocs. De loin, ils sont deux fois plus gros. */
	private static final double PIXEL = 3 / 16.0;
	/** Ouverture du rayon à la sortie du bloc et largeur de son couloir, en blocs. */
	private static final double MOUTH = 0.36, CORRIDOR = 2.1;
	private static final double WAVE_LENGTH = 2.6, WAVE_SPEED = 7.0;
	/** Une onde, de son front à sa traîne : épaisseur (en blocs) et couleur de chaque teinte. */
	private static final double[] TONE_END = {0.2, 0.5, 0.9, 1.35};
	private static final int[] PULL = {0xE0F2DCFF, 0xB0C46CFF, 0x78933CF5, 0x40601CC8}, PUSH = {0xE0DCF4FF, 0xB06CC8FF, 0x783C86F5, 0x401C48C8};

	private record Key(int ship, BlockPos pos) {
	}

	private static final class Beam {
		TractorPayloads.Beam now;
		/** 0 : éteint, 0,3 : il cherche, 1 : il tire. Tout change en douceur. */
		double glow, length, wide, tall, phase, last = Double.NaN;

		Beam(TractorPayloads.Beam now) {
			this.now = now;
		}
	}

	private static final Map<Key, Beam> BEAMS = new HashMap<>();
	private static @Nullable ClientLevel known;

	private TractorBeams() {
	}

	static void receive(TractorPayloads.Beam beam) {
		follow(Minecraft.getInstance().level);
		BEAMS.computeIfAbsent(new Key(beam.ship(), beam.pos()), key -> new Beam(beam)).now = beam;
	}

	private static void follow(@Nullable ClientLevel level) {
		if (known != level) {
			known = level;
			BEAMS.clear();
		}
	}

	static void collect(LevelRenderContext context) {
		if (BEAMS.isEmpty()) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		follow(level);
		if (level == null) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float partial = ShipPose.partial;
		double time = (level.getGameTime() + partial) / 20.0;
		for (Iterator<Map.Entry<Key, Beam>> each = BEAMS.entrySet().iterator(); each.hasNext();) {
			Map.Entry<Key, Beam> entry = each.next();
			Key key = entry.getKey();
			ShipEntity ship = key.ship < 0 ? null : level.getEntity(key.ship) instanceof ShipEntity found ? found : null;
			BlockState state = key.ship < 0 ? level.getBlockState(key.pos) : ship == null ? null : ship.getBlockState(key.pos);
			if (state == null || !(state.getBlock() instanceof TractorBlock)) {
				each.remove();
				continue;
			}
			draw(context, entry.getValue(), key.pos, state.getValue(TractorBlock.FACING), ship == null ? null : ShipPose.of(ship, partial), level, camera, partial, time);
		}
	}

	private static void draw(LevelRenderContext context, Beam beam, BlockPos pos, Direction facing, @Nullable ShipTransform pose, ClientLevel level, Vec3 camera, float partial, double time) {
		double dt = Double.isNaN(beam.last) ? 0 : Mth.clamp(time - beam.last, 0, 0.25);
		beam.last = time;
		TractorPayloads.Beam now = beam.now;
		ShipEntity held = now.target() < 0 ? null : level.getEntity(now.target()) instanceof ShipEntity found ? found : null;
		boolean pulls = held != null || now.busy();
		double goal = now.length() == 0 ? 0 : pulls ? 1 : 0.3;
		beam.glow += Mth.clamp(goal - beam.glow, -dt * 2.5, dt * 2.5);
		beam.phase += dt * WAVE_SPEED * (pulls ? 1 : 0.35) * (now.push() ? -1 : 1);
		if (beam.glow <= 0.001) {
			beam.length = 0;
			return;
		}

		Vec3 axis = facing.getUnitVec3();
		Vec3 u = facing.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 from = Vec3.atCenterOf(pos).add(axis.scale(0.32));
		if (pose != null) {
			from = pose.toWorld(from);
			axis = pose.toWorldDir(axis);
			u = pose.toWorldDir(u);
		}
		double length = now.length() / 2.0, wide = CORRIDOR, tall = CORRIDOR;
		double neck = Math.min(6, length * 0.6);
		BoundingBox box = held == null ? null : held.getStorage().bounds();
		if (box != null) {
			// Le rayon vise le milieu du vaisseau et s'ouvre juste assez pour l'envelopper.
			ShipTransform there = ShipPose.of(held, partial);
			Vec3 middle = there.toWorld(new Vec3((box.minX() + box.maxX() + 1) / 2.0, (box.minY() + box.maxY() + 1) / 2.0, (box.minZ() + box.maxZ() + 1) / 2.0));
			Vec3 way = middle.subtract(from);
			double distance = way.length();
			if (distance > 0.5) {
				axis = way.scale(1 / distance);
				u = u.subtract(axis.scale(u.dot(axis))).normalize();
				double depth = half(there, box, axis);
				length = distance + depth + 0.6;
				neck = Math.max(1.0, distance - depth - 0.2);
				wide = Math.min(9, half(there, box, u) + 0.45);
				tall = Math.min(9, half(there, box, axis.cross(u)) + 0.45);
			}
		}
		double ease = beam.length == 0 ? 1 : 1 - Math.exp(-dt * 6);
		beam.length += (length - beam.length) * ease;
		beam.wide += (wide - beam.wide) * ease;
		beam.tall += (tall - beam.tall) * ease;
		if (from.distanceToSqr(camera) > SEE_DISTANCE * SEE_DISTANCE) {
			return;
		}

		double pixel = from.distanceToSqr(camera) > 32 * 32 ? PIXEL * 2 : PIXEL;
		Pixels pixels = new Pixels(from.subtract(camera), axis, u, axis.cross(u), pixel);
		pixels.shell(beam, neck, 1.0, beam.phase, now.push(), time);
		pixels.shell(beam, neck, 0.42, beam.phase * 1.35 + 1.1, now.push(), time);
		if (pixels.count > 0) {
			// Avant les vitres des vaisseaux : elles cacheraient les ondes au pilote.
			context.submitNodeCollector().order(-1).submitCustomGeometry(context.poseStack(), BeamLight.TYPE, pixels::emit);
		}
	}

	/** La demi-taille de la coque dans cette direction. */
	private static double half(ShipTransform pose, BoundingBox box, Vec3 dir) {
		Vec3 local = pose.toLocalDir(dir);
		return (Math.abs(local.x) * box.getXSpan() + Math.abs(local.y) * box.getYSpan() + Math.abs(local.z) * box.getZSpan()) / 2.0;
	}

	/**
	 * Des carrés tous de la même taille et d'une seule couleur, rangés sur une grille fixée au rayon : l'onde avance en les
	 * allumant l'un après l'autre. Le tour du rayon est un cercle en escalier, comme dessiné en pixels.
	 */
	private static final class Pixels {
		private final Vec3 start, axis, u, v;
		private final double pixel;
		private float[] corners = new float[1024 * 12];
		private int[] colors = new int[1024];
		int count;

		Pixels(Vec3 start, Vec3 axis, Vec3 u, Vec3 v, double pixel) {
			this.start = start;
			this.pixel = pixel;
			this.axis = axis.scale(pixel);
			this.u = u.scale(pixel);
			this.v = v.scale(pixel);
		}

		void shell(Beam beam, double neck, double size, double phase, boolean push, double time) {
			int slices = (int) Math.ceil(beam.length / pixel);
			double turnA = Math.cos(time * 2.2) * 0.11, turnB = Math.sin(time * 2.2) * 0.11;
			// Au repos, il ne reste que le front des ondes.
			double tail = 0.35 + 0.65 * beam.glow;
			for (int i = 0; i < slices; i++) {
				double s = (i + 0.5) * pixel;
				double glow = beam.glow * smooth(s / 0.4) * (1 - smooth((s - beam.length + 1.2) / 1.2));
				if (glow < 0.03) {
					continue;
				}
				double open = smooth(s / neck), close = 1 - 0.5 * smooth((s - beam.length + 1.6) / 1.6);
				double at = (s + phase) / WAVE_LENGTH;
				// Le front gonfle d'un pixel.
				double front = at - Math.floor(at);
				int swell = (push ? 1 - front : front) * WAVE_LENGTH < TONE_END[1] && size == 1.0 ? 1 : 0;
				int wide = Math.max(1, (int) Math.round(Mth.lerp(open, MOUTH, beam.wide) * close * size / pixel) + swell);
				int tall = Math.max(1, (int) Math.round(Mth.lerp(open, MOUTH, beam.tall) * close * size / pixel) + swell);
				int above = 0;
				for (int b = tall - 1; b >= 0; b--) {
					double ny = (b + 0.5) / tall;
					int reach = Math.max(1, (int) Math.round(wide * Math.sqrt(1 - ny * ny)));
					double nx = Math.sqrt(1 - ny * ny);
					for (int side = 0; side < 4; side++) {
						double x = (side & 1) == 0 ? nx : -nx, y = (side & 2) == 0 ? ny : -ny;
						int color = tone(at + ripple(x, y, turnA, turnB), push, tail, glow);
						if (color == 0) {
							continue;
						}
						int row = (side & 2) == 0 ? b : -b - 1, edge = (side & 1) == 0 ? reach : -reach;
						quad(edge, row, i, 0, 1, color);
						// Le dessus de chaque marche de l'escalier.
						int ledge = (side & 2) == 0 ? b + 1 : -b - 1;
						for (int a = above; a < reach; a++) {
							quad((side & 1) == 0 ? a : -a - 1, ledge, i, 1, 0, color);
						}
					}
					above = reach;
				}
			}
		}

		/** Le front de l'onde ondule un peu autour du rayon : sin 3θ et cos 3θ, sans calculer l'angle. */
		private static double ripple(double x, double y, double a, double b) {
			return (3 * y - 4 * y * y * y) * a + (4 * x * x * x - 3 * x) * b;
		}

		private static int tone(double at, boolean push, double tail, double glow) {
			double behind = at - Math.floor(at);
			behind = (push ? 1 - behind : behind) * WAVE_LENGTH;
			int[] tones = push ? PUSH : PULL;
			for (int i = 0; i < tones.length; i++) {
				if (behind < TONE_END[i] * tail) {
					return (int) ((tones[i] >>> 24) * glow) << 24 | tones[i] & 0xFFFFFF;
				}
			}
			return 0;
		}

		/** Un carré posé en (a, b) dans la tranche {@code slice} : il s'étend le long du rayon, et de (da, db) en travers. */
		private void quad(int a, int b, int slice, int da, int db, int color) {
			if (count == colors.length) {
				colors = Arrays.copyOf(colors, count * 2);
				corners = Arrays.copyOf(corners, count * 24);
			}
			colors[count] = color;
			int n = count++ * 12;
			corner(n, a, b, slice);
			corner(n + 3, a + da, b + db, slice);
			corner(n + 6, a + da, b + db, slice + 1);
			corner(n + 9, a, b, slice + 1);
		}

		private void corner(int n, int a, int b, int s) {
			corners[n] = (float) (start.x + u.x * a + v.x * b + axis.x * s);
			corners[n + 1] = (float) (start.y + u.y * a + v.y * b + axis.y * s);
			corners[n + 2] = (float) (start.z + u.z * a + v.z * b + axis.z * s);
		}

		void emit(PoseStack.Pose pose, VertexConsumer buffer) {
			for (int n = 0; n < count * 4; n++) {
				buffer.addVertex(pose, corners[n * 3], corners[n * 3 + 1], corners[n * 3 + 2]).setColor(colors[n >> 2]);
			}
		}
	}

	private static double smooth(double t) {
		double x = Mth.clamp(t, 0, 1);
		return x * x * (3 - 2 * x);
	}
}
