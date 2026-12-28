package fr.spacedeco.client.neon;

import fr.spacedeco.neon.Neon;
import fr.spacedeco.neon.NeonLinks;
import fr.spacedeco.neon.NeonMount;
import fr.spacedeco.neon.NeonShape;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/**
 * Un néon en aussi peu de faces que possible. Vu de face, chaque pixel est à sa place : des rectangles pour les traits droits, une image
 * découpée pour les formes rondes ou en biais. Les côtés du tube suivent son contour. Repère : u vers la droite, v vers le haut, n en
 * s'éloignant du mur, 32 pixels par bloc.
 */
final class NeonMesh {
	/** Les matières, dans l'ordre des teintes : tube, cœur, rail, blanc, métal, puis la lueur posée sur le mur. */
	static final int TUBE = 0, CORE = 1, RAIL = 2, WHITE = 3, METAL = 4, GLOW = 5, MATTERS = 6;
	/** Les formes trop découpées pour des rectangles : elles ont leur image, avec le rail, le tube et le cœur côte à côte. */
	static final Set<NeonShape> PICTURED = EnumSet.of(NeonShape.DIAGONAL, NeonShape.DOT, NeonShape.HALF_CORNER, NeonShape.TIP, NeonShape.CURVE, NeonShape.CURVE_2,
		NeonShape.CURVE_3, NeonShape.U_TURN, NeonShape.WAVE, NeonShape.RING, NeonShape.RING_2, NeonShape.TEE_ROUND, NeonShape.CROSS_ROUND, NeonShape.X,
		NeonShape.STAR, NeonShape.ROUNDABOUT);
	/** Demi-épaisseurs du rail, du tube et du cœur, dans l'ordre de l'image. */
	private static final float[] THICK = {3.1F, 2.1F, 1.1F};
	private static final int[] MATTER = {RAIL, TUBE, CORE};
	/** Marge de l'image des formes qui dépassent de leur case. */
	private static final int MARGIN = 8;
	/** Le rail est posé juste au-dessus de la lueur. */
	private static final float RAIL_AT = 0.6F;
	/** Rayon des angles arrondis quand le tube change de mur. */
	private static final int BEND = 11, AUTO_BEND = 7;
	/** La hauteur des deux barres d'une enseigne écartée. */
	private static final int[] BARS = {10, 20};
	private static final int P = NeonShape.P;

	/** Une face : ses quatre coins (u, v, n) dans l'ordre, l'axe vers lequel elle regarde, sa matière, et sa place dans l'image de la forme s'il y en a une. */
	record Face(float[] at, Direction toward, int matter, @Nullable NeonShape picture, float @Nullable [] uv) {
	}

	/** Une forme à plat toute prête : ses rectangles (rail, tube, cœur) si elle n'a pas d'image, le tour de son tube, et la place qu'elle prend. */
	private record Plan(List<List<int[]>> rectangles, List<float[]> walls, int[] bounds) {
	}

	private static final Map<NeonShape, Plan> PLANS = new ConcurrentHashMap<>();

	private final List<Face> faces = new ArrayList<>();
	private final NeonMount mount;
	private final boolean back;
	/** Le bas des côtés du tube, le dessus du tube, et le cœur qui dépasse. */
	private final float low, top, core;

	private NeonMesh(NeonMount mount, boolean back) {
		this.mount = mount;
		this.back = back;
		this.low = mount == NeonMount.FLUSH ? RAIL_AT : mount.height - 1.5F;
		this.top = mount.height + 1;
		this.core = mount.height + 2;
	}

	/** Une case d'une forme choisie ; {@code loose} : les côtés à fermer d'un embout, {@code back} : on peut la voir de derrière. */
	static List<Face> of(NeonShape shape, NeonMount mount, int column, int row, int loose, boolean back) {
		NeonMesh mesh = new NeonMesh(mount, back);
		for (int side = 0; side < 4; side++) {
			if ((loose >> side & 1) != 0) {
				mesh.cap(side);
			}
		}
		if (shape.kind == NeonShape.Kind.FLAT) {
			mesh.flat(shape, 0, column, row, shape.openSides(column, row), 0, P);
		} else {
			mesh.profile(shape);
		}
		return mesh.faces;
	}

	/** Un néon automatique, avec ces raccords. */
	static List<Face> joined(int links, boolean round, NeonMount mount, boolean back) {
		NeonMesh mesh = new NeonMesh(mount, back);
		NeonLinks.Joint joint = NeonLinks.joint(links, round);
		int climbing = 0;
		for (int side = 0; side < 4; side++) {
			if (NeonLinks.side(links, side) == NeonLinks.INNER) {
				climbing |= 1 << side;
			}
		}
		int bend = round ? AUTO_BEND : 0, stop = P - mount.height - (round ? AUTO_BEND : 3);
		mesh.flat(joint.shape(), joint.turns(), 0, 0, 15, climbing, stop);
		for (int side = 0; side < 4; side++) {
			if (NeonLinks.side(links, side) == NeonLinks.INNER) {
				mesh.climb(side, stop, bend);
			} else if (NeonLinks.side(links, side) == NeonLinks.OUTER) {
				mesh.wrap(side, P, round);
			}
		}
		return mesh.faces;
	}

	/** Une case d'une enseigne : ses lettres, et pour une enseigne écartée les deux barres qui les tiennent. */
	static List<Face> written(SignLayout layout, NeonMount mount, int column, boolean back) {
		NeonMesh mesh = new NeonMesh(mount, back);
		int from = column * P;
		boolean spaced = mount == NeonMount.SPACED;
		if (!spaced) {
			mesh.letters(layout.rail(), from, RAIL_AT, RAIL);
		}
		mesh.letters(layout.tube(), from, mesh.top, TUBE);
		mesh.letters(layout.core(), from, mesh.top + 0.5F, CORE);
		for (float[] wall : layout.walls()) {
			mesh.wall(NeonDrawing.clip(wall, from, 0, from + P, P), from, 0);
		}
		if (spaced) {
			float left = Math.round(layout.left) + 1, right = Math.round(layout.right) - 1, h = mount.height;
			for (int v : BARS) {
				float a = Math.max(left, from), b = Math.min(right, from + P);
				if (a < b) {
					mesh.box(a - from, v, h - 3, b - from, v + 2, h - 1, METAL, 10 | (a == left ? 4 : 0) | (b == right ? 1 : 0));
				}
				for (float u : new float[] {left + 1, right - 3}) {
					// Une attache appartient à la case où elle commence.
					if (u >= from && u < from + P) {
						mesh.box(u - from, v, 0, u + 2 - from, v + 2, h - 3, METAL, 15);
					}
				}
			}
		}
		return mesh.faces;
	}

	private void letters(List<int[]> rectangles, int from, float n, int matter) {
		for (int[] r : rectangles) {
			int a = Math.max(r[0], from), b = Math.min(r[2], from + P);
			if (a < b) {
				plane(a - from, r[1], b - from, r[3], n, matter);
			}
		}
	}

	// ---------------------------------------------------------------- les morceaux simples

	private void face(Direction toward, int matter, float... at) {
		faces.add(new Face(at, toward, matter, null, null));
	}

	/** Un rectangle vu de face. */
	private void plane(float u0, float v0, float u1, float v1, float n, int matter) {
		face(Direction.UP, matter, u0, v0, n, u1, v0, n, u1, v1, n, u0, v1, n);
	}

	/** Le même, vu de derrière. */
	private void behind(float u0, float v0, float u1, float v1, float n, int matter) {
		face(Direction.DOWN, matter, u0, v0, n, u1, v0, n, u1, v1, n, u0, v1, n);
	}

	/** Une boîte, avec les côtés demandés (droite 1, haut 2, gauche 4, bas 8). */
	private void box(float u0, float v0, float n0, float u1, float v1, float n1, int matter, int sides) {
		plane(u0, v0, u1, v1, n1, matter);
		if ((sides & 1) != 0) {
			face(Direction.EAST, matter, u1, v0, n0, u1, v1, n0, u1, v1, n1, u1, v0, n1);
		}
		if ((sides & 2) != 0) {
			face(Direction.NORTH, matter, u0, v1, n0, u1, v1, n0, u1, v1, n1, u0, v1, n1);
		}
		if ((sides & 4) != 0) {
			face(Direction.WEST, matter, u0, v0, n0, u0, v1, n0, u0, v1, n1, u0, v0, n1);
		}
		if ((sides & 8) != 0) {
			face(Direction.SOUTH, matter, u0, v0, n0, u1, v0, n0, u1, v0, n1, u0, v0, n1);
		}
		if (back) {
			behind(u0, v0, u1, v1, n0, matter);
		}
	}

	/** Le côté du tube le long de cette ligne, décalée de sa case ; le plein est à gauche. */
	private void wall(float @Nullable [] line, int u, int v) {
		if (line == null) {
			return;
		}
		float du = line[2] - line[0], dv = line[3] - line[1];
		Direction toward = Math.abs(du) > Math.abs(dv) ? du > 0 ? Direction.SOUTH : Direction.NORTH : dv > 0 ? Direction.EAST : Direction.WEST;
		face(toward, TUBE, line[0] - u, line[1] - v, low, line[2] - u, line[3] - v, low, line[2] - u, line[3] - v, top, line[0] - u, line[1] - v, top);
	}

	/** Une patte : une plaque sur le mur, un pied, et la bague qui tient le tube. */
	private void clip(float atU, float atV, int wide) {
		int u = Math.round(atU), v = Math.round(atV);
		plane(u - 3, v - 3, u + 3, v + 3, RAIL_AT, WHITE);
		if (back) {
			behind(u - 3, v - 3, u + 3, v + 3, RAIL_AT, WHITE);
		}
		int n = faces.size();
		box(u - 1, v - 1, 0, u + 1, v + 1, 5, METAL, 15);
		// Le dessus du pied est caché par la bague.
		faces.remove(n);
		box(u - 3 - wide, v - 3 - wide, 5, u + 3 + wide, v + 3 + wide, 6, WHITE, 15);
	}

	/** L'embout qui ferme un tube au bord d'une case. */
	private void cap(int side) {
		int a = mount == NeonMount.SPACED ? 5 : 0, b = mount == NeonMount.SPACED ? 11 : 5;
		switch (side) {
			case 0 -> box(P - 3, 13, a, P, 19, b, WHITE, 15);
			case 1 -> box(13, P - 3, a, 19, P, b, WHITE, 15);
			case 2 -> box(0, 13, a, 3, 19, b, WHITE, 15);
			default -> box(13, 0, a, 19, 3, b, WHITE, 15);
		}
	}

	// ---------------------------------------------------------------- les formes à plat

	private static Plan plan(NeonShape shape) {
		return PLANS.computeIfAbsent(shape, key -> {
			int over = shape.over, u1 = shape.w * P + over, v1 = shape.h * P + over;
			List<List<int[]>> rectangles = new ArrayList<>();
			int[] bounds = {u1, v1, -over, -over};
			for (float thick : THICK) {
				NeonDrawing drawing = new NeonDrawing(-over, -over, u1, v1, (u, v) -> shape.distance(u + 0.5F, v + 0.5F) < thick);
				rectangles.add(PICTURED.contains(shape) ? List.of() : drawing.rectangles());
			}
			for (int v = -over; v < v1; v++) {
				for (int u = -over; u < u1; u++) {
					if (shape.distance(u + 0.5F, v + 0.5F) < THICK[0]) {
						bounds[0] = Math.min(bounds[0], u);
						bounds[1] = Math.min(bounds[1], v);
						bounds[2] = Math.max(bounds[2], u + 1);
						bounds[3] = Math.max(bounds[3], v + 1);
					}
				}
			}
			return new Plan(rectangles, new NeonDrawing(-over, -over, u1, v1, (u, v) -> shape.distance(u + 0.5F, v + 0.5F) < THICK[1]).outline(), bounds);
		});
	}

	/** Un point du dessin après des quarts de tour (sens inverse des aiguilles) d'une case. */
	private static float[] turned(float u, float v, int turns) {
		for (int i = 0; i < turns; i++) {
			float t = u;
			u = P - v;
			v = t;
		}
		return new float[] {u, v};
	}

	private static float[] turned(float a, float b, float c, float d, int turns) {
		float[] p = turned(a, b, turns), q = turned(c, d, turns);
		return new float[] {p[0], p[1], q[0], q[1]};
	}

	/**
	 * Une forme à plat. {@code open} : les côtés où le tube continue, qu'on ne ferme pas ; {@code climbing} : ceux où il s'arrête avant,
	 * à {@code stop}, parce qu'il monte sur l'autre mur.
	 */
	private void flat(NeonShape shape, int turns, int column, int row, int open, int climbing, int stop) {
		Plan plan = plan(shape);
		boolean spaced = mount == NeonMount.SPACED;
		int u = column * P, v = row * P;
		float[] heights = {RAIL_AT, top, core};
		float cutU0 = (climbing & 4) != 0 ? P - stop : -P, cutV0 = (climbing & 8) != 0 ? P - stop : -P, cutU1 = (climbing & 1) != 0 ? stop : 2 * P, cutV1 = (climbing & 2) != 0 ? stop : 2 * P;
		for (int layer = spaced ? 1 : 0; layer < 3; layer++) {
			boolean turnedOver = back && layer == (spaced ? 1 : 0);
			if (PICTURED.contains(shape)) {
				picture(shape, plan, turns, column, row, layer, heights[layer], false);
				if (turnedOver) {
					picture(shape, plan, turns, column, row, layer, spaced ? low : RAIL_AT, true);
				}
				continue;
			}
			for (int[] r : plan.rectangles.get(layer)) {
				float[] at = turned(r[0], r[1], r[2], r[3], turns);
				float u0 = Math.min(at[0], at[2]), v0 = Math.min(at[1], at[3]), u1 = Math.max(at[0], at[2]), v1 = Math.max(at[1], at[3]);
				if (layer > 0) {
					u0 = Math.max(u0, cutU0);
					v0 = Math.max(v0, cutV0);
					u1 = Math.min(u1, cutU1);
					v1 = Math.min(v1, cutV1);
				}
				if (u0 < u1 && v0 < v1) {
					plane(u0, v0, u1, v1, heights[layer], MATTER[layer]);
					if (turnedOver) {
						behind(u0, v0, u1, v1, spaced ? low : RAIL_AT, MATTER[layer]);
					}
				}
			}
		}
		for (float[] line : plan.walls) {
			float[] wall = turned(line[0], line[1], line[2], line[3], turns);
			if (shape.single()) {
				wall = continued(wall, open) ? null : climbing == 0 ? wall : NeonDrawing.clip(wall, cutU0, cutV0, cutU1, cutV1);
			} else {
				wall = continued(wall, shape, column, row, open) ? null : NeonDrawing.clip(wall, u, v, u + P, v + P);
			}
			wall(wall, u, v);
		}
		for (int i = 0; i < shape.ends.length; i += 3) {
			end(shape.ends[i], shape.ends[i + 1], shape.ends[i + 2] == 1, turns);
		}
		if (spaced) {
			for (int i = 0; i < shape.clips.length; i += 2) {
				if (shape.clips[i] < u || shape.clips[i] >= u + P || shape.clips[i + 1] < v || shape.clips[i + 1] >= v + P) {
					continue;
				}
				// Au pied d'un tube qui monte, la patte recule pour ne pas le toucher.
				float[] at = turned((climbing != 0 && shape == NeonShape.END ? 13 : shape.clips[i]) - u, shape.clips[i + 1] - v, turns);
				clip(at[0], at[1], shape.wide);
			}
		}
	}

	/** Cette ligne ferme-t-elle le tube au bord de la case, là où il continue chez le voisin ? */
	private static boolean continued(float[] line, int open) {
		return line[0] == line[2] && (line[0] == P && (open & 1) != 0 || line[0] == 0 && (open & 4) != 0)
			|| line[1] == line[3] && (line[1] == P && (open & 2) != 0 || line[1] == 0 && (open & 8) != 0);
	}

	private static boolean continued(float[] line, NeonShape shape, int column, int row, int open) {
		float u = column * P, v = row * P;
		return line[0] == line[2] && (line[0] == shape.w * P || line[0] == 0) && continued(new float[] {line[0] - u, 0, line[2] - u, 1}, open)
			|| line[1] == line[3] && (line[1] == shape.h * P || line[1] == 0) && continued(new float[] {0, line[1] - v, 1, line[3] - v}, open);
	}

	/** Une couche d'une forme qui a son image : un seul rectangle, au ras du dessin. */
	private void picture(NeonShape shape, Plan plan, int turns, int column, int row, int layer, float n, boolean reversed) {
		int margin = shape.over > 0 ? MARGIN : 0, u = column * P, v = row * P, wide = shape.w * P + 2 * margin, high = shape.h * P + 2 * margin;
		int[] b = plan.bounds;
		float u0 = shape.single() ? b[0] : Math.max(b[0], u), v0 = shape.single() ? b[1] : Math.max(b[1], v);
		float u1 = shape.single() ? b[2] : Math.min(b[2], u + P), v1 = shape.single() ? b[3] : Math.min(b[3], v + P);
		float[] corners = {u0, v0, u1, v0, u1, v1, u0, v1}, at = new float[12], uv = new float[8];
		for (int i = 0; i < 4; i++) {
			float[] point = turned(corners[i * 2] - u, corners[i * 2 + 1] - v, turns);
			at[i * 3] = point[0];
			at[i * 3 + 1] = point[1];
			at[i * 3 + 2] = n;
			uv[i * 2] = (layer * wide + corners[i * 2] + margin) / (3 * wide);
			uv[i * 2 + 1] = 1 - (corners[i * 2 + 1] + margin) / high;
		}
		faces.add(new Face(at, reversed ? Direction.DOWN : Direction.UP, MATTER[layer], shape, uv));
	}

	private void end(int u, int v, boolean left, int turns) {
		int from = left ? u - 4 : u;
		float[] at = turned(from, v - 3, from + 4, v + 3, turns);
		boolean spaced = mount == NeonMount.SPACED;
		box(Math.min(at[0], at[2]), Math.min(at[1], at[3]), spaced ? 5 : 0, Math.max(at[0], at[2]), Math.max(at[1], at[3]), spaced ? 11 : 5, WHITE, 15);
	}

	// ---------------------------------------------------------------- le tube qui change de mur

	/** Un quart de cercle, du début à la fin ; {@code turn} : 1 s'il tourne vers la pièce, -1 vers le mur. */
	private static void arc(List<float[]> path, float centerS, float centerN, float radius, int turn, int steps) {
		for (int i = 0; i <= steps; i++) {
			double angle = Math.PI / 2 * i / steps;
			path.add(new float[] {centerS + radius * (float) Math.sin(angle), centerN - turn * radius * (float) Math.cos(angle)});
		}
	}

	/** Le tube quitte ce mur et monte le long du mur d'en face. */
	private void climb(int side, float from, int bend) {
		int h = mount.height;
		if (mount == NeonMount.FLUSH) {
			face(way(side ^ 2), RAIL, corners(side, new float[] {P - RAIL_AT, RAIL_AT}, new float[] {P - RAIL_AT, P}, 13, 19));
		}
		List<float[]> path = new ArrayList<>();
		path.add(new float[] {from, h});
		if (bend == 0) {
			path.add(new float[] {P - h, h});
		} else {
			arc(path, P - h - bend, h + bend, bend, 1, bend == BEND ? 4 : 3);
		}
		path.add(new float[] {P - h, P});
		tube(side, path);
	}

	/** Le tube fait le tour d'un angle qui dépasse, jusqu'au bas de cette case : le néon de l'autre mur prend la suite. */
	private void wrap(int side, float from, boolean round) {
		int h = mount.height;
		if (mount == NeonMount.FLUSH) {
			face(Direction.UP, RAIL, corners(side, new float[] {P, RAIL_AT}, new float[] {P + RAIL_AT, RAIL_AT}, 13, 19));
		}
		List<float[]> path = new ArrayList<>();
		if (from < P) {
			path.add(new float[] {from, h});
		}
		if (round) {
			arc(path, P, 0, h, -1, h > 4 ? 4 : 2);
		} else {
			path.add(new float[] {P, h});
			path.add(new float[] {P + h, h});
			path.add(new float[] {P + h, 0});
		}
		tube(side, path);
	}

	private static Direction way(int side) {
		return Neon.SIDES[side];
	}

	/** Un point du profil d'un côté : {@code along} vers ce côté, {@code across} en travers. */
	private static void corner(float[] at, int i, int side, float along, float across, float n) {
		at[i * 3] = side == 0 ? along : side == 1 ? P - across : side == 2 ? P - along : across;
		at[i * 3 + 1] = side == 0 ? across : side == 1 ? along : side == 2 ? P - across : P - along;
		at[i * 3 + 2] = n;
	}

	private static float[] corners(int side, float[] a, float[] b, float from, float to) {
		float[] at = new float[12];
		corner(at, 0, side, a[0], from, a[1]);
		corner(at, 1, side, b[0], from, b[1]);
		corner(at, 2, side, b[0], to, b[1]);
		corner(at, 3, side, a[0], to, a[1]);
		return at;
	}

	/** Un tube carré le long d'un chemin vu de profil ; la pièce est à gauche du chemin, et c'est là que le cœur se voit. */
	private void tube(int side, List<float[]> path) {
		int n = path.size();
		float[][] out = new float[n][];
		for (int i = 0; i < n; i++) {
			float[] before = path.get(Math.max(0, i - 1)), here = path.get(i), after = path.get(Math.min(n - 1, i + 1));
			float[] a = left(before, here), b = left(here, after);
			if (i == 0) {
				// Le début et la fin sont droits, même quand le tube s'arrondit tout de suite : ils touchent le tube d'à côté sans fente.
				a = b = new float[] {0, 1};
			} else if (i == n - 1) {
				a = b = new float[] {here[0] < before[0] || here[1] > before[1] ? -1 : 1, 0};
			}
			// À un angle, le décalage suit la bissectrice : les faces se rejoignent sans trou.
			float scale = 1 / Math.max(0.3F, 1 + a[0] * b[0] + a[1] * b[1]);
			out[i] = new float[] {(a[0] + b[0]) * scale, (a[1] + b[1]) * scale};
		}
		float under = low - mount.height;
		for (int i = 0; i + 1 < n; i++) {
			float[] a = path.get(i), b = path.get(i + 1);
			if (Math.hypot(a[0] - b[0], a[1] - b[1]) < 0.01) {
				continue;
			}
			float[] room = left(a, b);
			Direction toward = Math.abs(room[1]) >= Math.abs(room[0]) ? room[1] > 0 ? Direction.UP : Direction.DOWN : way(room[0] > 0 ? side : side ^ 2);
			face(toward, TUBE, corners(side, at(a, out[i], 1), at(b, out[i + 1], 1), 14, 18));
			face(toward, CORE, corners(side, at(a, out[i], 2), at(b, out[i + 1], 2), 15, 17));
			if (back) {
				face(toward.getOpposite(), TUBE, corners(side, at(a, out[i], under), at(b, out[i + 1], under), 14, 18));
			}
			for (int across = 14; across <= 18; across += 4) {
				float[] at = new float[12];
				float[][] points = {at(a, out[i], under), at(b, out[i + 1], under), at(b, out[i + 1], 1), at(a, out[i], 1)};
				for (int k = 0; k < 4; k++) {
					corner(at, k, side, points[k][0], across, points[k][1]);
				}
				face(way(across == 14 ? side + 3 & 3 : side + 1 & 3), TUBE, at);
			}
		}
	}

	private static float[] left(float[] a, float[] b) {
		float s = b[0] - a[0], n = b[1] - a[1], length = Math.max(1e-6F, (float) Math.hypot(s, n));
		return new float[] {-n / length, s / length};
	}

	private static float[] at(float[] point, float[] out, float far) {
		return new float[] {point[0] + out[0] * far, point[1] + out[1] * far};
	}

	/** Les formes de coin de pièce. */
	private void profile(NeonShape shape) {
		boolean spaced = mount == NeonMount.SPACED, plug = shape.kind == NeonShape.Kind.PLUG;
		if (!spaced) {
			plane(0, 13, plug ? 19 : P, 19, RAIL_AT, RAIL);
			if (back) {
				behind(0, 13, plug ? 19 : P, 19, RAIL_AT, RAIL);
			}
		}
		switch (shape.kind) {
			case INNER -> climb(0, 0, shape.round ? BEND : 0);
			case OUTER -> wrap(0, 0, shape.round);
			default -> {
				tube(0, List.of(new float[] {0, mount.height}, new float[] {16, mount.height}, new float[] {16, 0}));
				box(12, 12, 0, 20, 20, spaced ? 2 : 1, WHITE, 15);
			}
		}
		if (spaced) {
			clip(plug ? 6 : 10, 16, 0);
		}
	}
}
