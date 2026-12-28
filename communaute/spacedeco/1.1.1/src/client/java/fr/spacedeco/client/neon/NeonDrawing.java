package fr.spacedeco.client.neon;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Un dessin en pixels, réduit au moins de morceaux possible : les rectangles qui le couvrent et les murs qui en font le tour. */
final class NeonDrawing {
	/** Un tracé en marches d'escalier devient une ligne droite s'il ne s'en écarte pas plus que ça, en pixels ; de plus en plus strict si ça dépasse. */
	private static final float[] SMOOTH = {0.4F, 0.3F, 0.2F, 0.1F};

	/** Ce pixel est-il plein ? */
	@FunctionalInterface
	interface Pixels {
		boolean at(int u, int v);
	}

	private final int u0, v0, w, h;
	private final boolean[] full;

	NeonDrawing(int u0, int v0, int u1, int v1, Pixels pixels) {
		this.u0 = u0;
		this.v0 = v0;
		this.w = u1 - u0;
		this.h = v1 - v0;
		this.full = new boolean[w * h];
		for (int v = 0; v < h; v++) {
			for (int u = 0; u < w; u++) {
				full[v * w + u] = pixels.at(u + u0, v + v0);
			}
		}
	}

	private boolean full(int u, int v) {
		return u >= 0 && v >= 0 && u < w && v < h && full[v * w + u];
	}

	// ---------------------------------------------------------------- les rectangles

	/** Des rectangles (u0, v0, u1, v1) qui couvrent tout le dessin ; ils peuvent se chevaucher, puisqu'ils ont la même couleur. */
	List<int[]> rectangles() {
		int[] left = new int[w * h], right = new int[w * h];
		for (int v = 0; v < h; v++) {
			for (int u = 0; u < w; u++) {
				left[v * w + u] = !full(u, v) ? 0 : u == 0 ? 1 : left[v * w + u - 1] + 1;
			}
			for (int u = w - 1; u >= 0; u--) {
				right[v * w + u] = !full(u, v) ? 0 : u == w - 1 ? 1 : right[v * w + u + 1] + 1;
			}
		}
		boolean[] done = new boolean[w * h];
		List<int[]> found = new ArrayList<>();
		for (int at = 0; at < done.length; at++) {
			if (!full[at] || done[at]) {
				continue;
			}
			int[] best = largest(at % w, at / w, left, right);
			found.add(best);
			for (int v = best[1]; v < best[3]; v++) {
				Arrays.fill(done, v * w + best[0], v * w + best[2], true);
			}
		}
		prune(found);
		for (int[] r : found) {
			r[0] += u0;
			r[1] += v0;
			r[2] += u0;
			r[3] += v0;
		}
		return found;
	}

	/** Le plus grand rectangle plein qui contient ce pixel. */
	private int[] largest(int u, int v, int[] left, int[] right) {
		int[] best = {u, v, u + 1, v + 1};
		int size = 0, l = w, r = w;
		for (int low = v; low >= 0 && full(u, low); low--) {
			l = Math.min(l, left[low * w + u]);
			r = Math.min(r, right[low * w + u]);
			int a = l, b = r;
			for (int high = v; high < h && full(u, high); high++) {
				a = Math.min(a, left[high * w + u]);
				b = Math.min(b, right[high * w + u]);
				int here = (a + b - 1) * (high - low + 1);
				if (here > size) {
					size = here;
					best = new int[] {u - a + 1, low, u + b, high + 1};
				}
			}
		}
		return best;
	}

	/** Enlève les rectangles que les autres couvrent déjà. */
	private void prune(List<int[]> found) {
		int[] times = new int[w * h];
		found.forEach(r -> add(times, r, 1));
		found.sort((a, b) -> Integer.compare((a[2] - a[0]) * (a[3] - a[1]), (b[2] - b[0]) * (b[3] - b[1])));
		found.removeIf(r -> {
			for (int v = r[1]; v < r[3]; v++) {
				for (int u = r[0]; u < r[2]; u++) {
					if (times[v * w + u] < 2) {
						return false;
					}
				}
			}
			add(times, r, -1);
			return true;
		});
	}

	private void add(int[] times, int[] r, int n) {
		for (int v = r[1]; v < r[3]; v++) {
			for (int u = r[0]; u < r[2]; u++) {
				times[v * w + u] += n;
			}
		}
	}

	// ---------------------------------------------------------------- le contour

	/** Le tour du dessin : des lignes (u0, v0, u1, v1) avec le plein à gauche. Les escaliers y sont lissés, pas les vrais angles. */
	List<float[]> outline() {
		// Quatre bords par pixel : bas, droite, haut, gauche.
		boolean[] seen = new boolean[w * h * 4];
		List<float[]> lines = new ArrayList<>();
		for (int at = 0; at < w * h; at++) {
			for (int side = 0; side < 4; side++) {
				if (full[at] && !seen[at * 4 + side] && edge(at % w, at / w, side)) {
					lines.addAll(around(walk(at % w, at / w, side, seen)));
				}
			}
		}
		return lines;
	}

	private static final int[] DU = {0, 1, 0, -1}, DV = {-1, 0, 1, 0};

	/** Ce pixel plein a-t-il du vide de ce côté ? */
	private boolean edge(int u, int v, int side) {
		return full(u, v) && !full(u + DU[side], v + DV[side]);
	}

	/** Suit un bord jusqu'à revenir au départ ; rend les coins où il tourne. */
	private List<int[]> walk(int u, int v, int side, boolean[] seen) {
		List<int[]> corners = new ArrayList<>();
		int startU = u, startV = v, start = side;
		do {
			seen[(v * w + u) * 4 + side] = true;
			int next = side + 1 & 3;
			// Le bord avance vers le côté suivant ; il tourne autour de ce pixel, continue sur le voisin, ou bute sur un autre.
			int au = u + DU[next], av = v + DV[next], bu = au + DU[side], bv = av + DV[side];
			if (!full(au, av)) {
				corners.add(new int[] {corner(u, side, true), corner(v, side, false)});
				side = next;
			} else if (full(bu, bv)) {
				corners.add(new int[] {corner(u, side, true), corner(v, side, false)});
				u = bu;
				v = bv;
				side = side + 3 & 3;
			} else {
				u = au;
				v = av;
			}
		} while (u != startU || v != startV || side != start);
		return corners;
	}

	/** Le coin de ce pixel où finit ce bord. */
	private static int corner(int at, int side, boolean horizontal) {
		return at + (horizontal ? side == 0 || side == 1 ? 1 : 0 : side == 1 || side == 2 ? 1 : 0);
	}

	/** Un point du tracé lissé, avec le premier coin qui le suit et le dernier qui le précède dans le tracé en pixels. */
	private record Point(float u, float v, int next, int last) {
	}

	/** Le tour le plus simple qui reste sous les pixels ; sinon les pixels eux-mêmes. */
	private List<float[]> around(List<int[]> corners) {
		for (float smooth : SMOOTH) {
			List<float[]> lines = polygon(corners, smooth);
			if (lines.stream().allMatch(this::covered)) {
				return lines;
			}
		}
		List<float[]> lines = new ArrayList<>();
		for (int i = 0; i < corners.size(); i++) {
			int[] a = corners.get(i), b = corners.get((i + 1) % corners.size());
			lines.add(new float[] {a[0] + u0, a[1] + v0, b[0] + u0, b[1] + v0});
		}
		return lines;
	}

	/** Cette ligne reste-t-elle sous le dessin, du côté plein ? */
	private boolean covered(float[] line) {
		float du = line[2] - line[0], dv = line[3] - line[1], length = (float) Math.hypot(du, dv);
		int steps = Math.max(4, (int) (length * 4));
		for (int i = 0; i < steps; i++) {
			float at = (i + 0.5F) / steps;
			if (!full((int) Math.floor(line[0] + du * at - dv / length * 0.15F - u0), (int) Math.floor(line[1] + dv * at + du / length * 0.15F - v0))) {
				return false;
			}
		}
		return true;
	}

	private List<float[]> polygon(List<int[]> corners, float smooth) {
		int n = corners.size();
		List<float[]> lines = new ArrayList<>();
		List<Point> points = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			int[] before = corners.get((i + n - 1) % n), a = corners.get(i), b = corners.get((i + 1) % n), after = corners.get((i + 2) % n);
			int du = b[0] - a[0], dv = b[1] - a[1], length = Math.abs(du + dv);
			int in = Integer.signum((a[0] - before[0]) * dv - (a[1] - before[1]) * du), out = Integer.signum(du * (after[1] - b[1]) - dv * (after[0] - b[0]));
			if (in != out && length < 5) {
				// Une marche : on passe par son milieu.
				add(points, new Point((a[0] + b[0]) / 2F, (a[1] + b[1]) / 2F, (i + 1) % n, i));
			} else {
				add(points, new Point(a[0], a[1], i, i));
				add(points, new Point(b[0], b[1], (i + 1) % n, (i + 1) % n));
			}
		}
		if (points.size() > 1 && apart(points.getFirst(), points.getLast()) < 0.01F) {
			points.removeLast();
		}
		int first = 0, far = 0;
		for (int i = 1; i < points.size(); i++) {
			first = points.get(i).u + points.get(i).v < points.get(first).u + points.get(first).v ? i : first;
		}
		Collections.rotate(points, -first);
		points.add(points.getFirst());
		for (int i = 1; i < points.size(); i++) {
			far = apart(points.get(0), points.get(i)) > apart(points.get(0), points.get(far)) ? i : far;
		}
		boolean[] kept = new boolean[points.size()];
		kept[0] = kept[far] = kept[points.size() - 1] = true;
		smooth(points, 0, far, kept, smooth);
		smooth(points, far, points.size() - 1, kept, smooth);
		// Chaque ligne recule jusque sous les pixels : si elle dépassait dans le creux d'une marche, on verrait l'intérieur du tube.
		List<float[]> sides = new ArrayList<>();
		Point last = points.getFirst();
		for (int i = 1; i < kept.length; i++) {
			if (kept[i]) {
				Point point = points.get(i);
				float du = point.u - last.u, dv = point.v - last.v, length = apart(last, point), inU = -dv / length, inV = du / length, deep = 0;
				for (int k = last.next, count = (point.last - last.next + n) % n; count >= 0; k = (k + 1) % n, count--) {
					deep = Math.max(deep, (corners.get(k)[0] - last.u) * inU + (corners.get(k)[1] - last.v) * inV);
				}
				sides.add(new float[] {last.u + inU * deep, last.v + inV * deep, point.u + inU * deep, point.v + inV * deep});
				last = point;
			}
		}
		for (int i = 0; i < sides.size(); i++) {
			float[] a = meet(sides.get((i + sides.size() - 1) % sides.size()), sides.get(i)), b = meet(sides.get(i), sides.get((i + 1) % sides.size()));
			if (Math.hypot(a[0] - b[0], a[1] - b[1]) > 0.01) {
				lines.add(new float[] {a[0] + u0, a[1] + v0, b[0] + u0, b[1] + v0});
			}
		}
		return lines;
	}

	private static void add(List<Point> points, Point point) {
		if (points.isEmpty() || apart(points.getLast(), point) > 0.01F) {
			points.add(point);
		}
	}

	/** Où deux lignes qui se suivent se rejoignent. */
	private static float[] meet(float[] a, float[] b) {
		float au = a[2] - a[0], av = a[3] - a[1], bu = b[2] - b[0], bv = b[3] - b[1], cross = au * bv - av * bu;
		float[] middle = {(a[2] + b[0]) / 2, (a[3] + b[1]) / 2};
		if (Math.abs(cross) < 0.1F * Math.hypot(au, av) * Math.hypot(bu, bv)) {
			return middle;
		}
		float t = ((b[0] - a[0]) * bv - (b[1] - a[1]) * bu) / cross;
		// Une ligne droite garde sa place exacte : c'est à elle qu'on reconnaît le bord d'une case.
		float u = au == 0 ? a[0] : bu == 0 ? b[0] : a[0] + au * t, v = av == 0 ? a[1] : bv == 0 ? b[1] : a[1] + av * t;
		return Math.hypot(u - middle[0], v - middle[1]) > 2.5 ? middle : new float[] {u, v};
	}

	private static float apart(Point a, Point b) {
		return (float) Math.hypot(a.u - b.u, a.v - b.v);
	}

	/** Garde seulement les points dont le tracé s'écarterait trop sans eux. */
	private static void smooth(List<Point> points, int from, int to, boolean[] kept, float smooth) {
		if (to - from < 2) {
			return;
		}
		Point a = points.get(from), b = points.get(to);
		float length = Math.max(1e-6F, apart(a, b)), worst = 0;
		int at = from;
		for (int i = from + 1; i < to; i++) {
			Point p = points.get(i);
			float off = Math.abs((p.u - a.u) * (b.v - a.v) - (p.v - a.v) * (b.u - a.u)) / length;
			if (off > worst) {
				worst = off;
				at = i;
			}
		}
		if (worst > smooth) {
			kept[at] = true;
			smooth(points, from, at, kept, smooth);
			smooth(points, at, to, kept, smooth);
		}
	}

	/** La partie d'une ligne dans un rectangle, ou null. Une ligne sur le bord revient au rectangle qui a le plein. */
	static float[] clip(float[] line, float u0, float v0, float u1, float v1) {
		float du = line[2] - line[0], dv = line[3] - line[1], from = 0, to = 1;
		float[] speed = {-du, du, -dv, dv}, room = {line[0] - u0, u1 - line[0], line[1] - v0, v1 - line[1]};
		for (int i = 0; i < 4; i++) {
			if (Math.abs(speed[i]) < 1e-6F) {
				if (room[i] < 0) {
					return null;
				}
			} else if (speed[i] < 0) {
				from = Math.max(from, room[i] / speed[i]);
			} else {
				to = Math.min(to, room[i] / speed[i]);
			}
		}
		if (to - from < 1e-4F) {
			return null;
		}
		float middle = (from + to) / 2, length = (float) Math.hypot(du, dv), inU = line[0] + du * middle - dv / length * 0.01F, inV = line[1] + dv * middle + du / length * 0.01F;
		return inU < u0 || inU > u1 || inV < v0 || inV > v1 ? null
			: new float[] {line[0] + du * from, line[1] + dv * from, line[0] + du * to, line[1] + dv * to};
	}
}
