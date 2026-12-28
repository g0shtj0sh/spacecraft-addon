package fr.spacedeco.client.neon;

import fr.spacedeco.neon.SignStyle;
import fr.spacedeco.neon.SignWords;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Un texte mis en place sur une enseigne : aussi grand que la largeur le permet, au milieu, calé sur les pixels. Les tracés sont en
 * pixels, 32 par bloc, depuis le bas à gauche.
 */
final class SignLayout {
	/** Demi-épaisseurs, en pixels : le cœur blanc, le tube, le rail qui le porte. */
	static final float CORE = 0.75F, TUBE = 1.6F, RAIL = 2.6F;
	private static final int P = 32;
	/** Taille d'une case de lueur, et de combien de cases la lueur déborde. */
	static final int CELL = 8, SPILL = 2;
	/** Marge du texte, avec un cadre et sans ; et la place du cadre. */
	private static final int MARGIN = 4, FRAMED = 9;
	private static final double FRAME = 2.5, FRAME_BEND = 6;
	/** Sous cette taille, les lettres attachées se bouchent. */
	private static final double SMALLEST_SCRIPT = 2.35, LARGEST_SCRIPT = 4.6;

	/** Les tracés : x0, y0, x1, y1 de chaque petit segment. */
	final float[] segments;
	/** Tout le texte tient-il ? Sinon, il est coupé. */
	final boolean whole;
	/** Jusqu'où le texte va, en pixels. */
	final float left, right;
	final int width;
	/** La distance de chaque pixel au tube, calculée seulement autour des tubes. */
	private final float[] near;
	/** La force de la lueur, tous les {@link #CELL} pixels, débord compris. */
	private final float[] glow;
	/** Les lettres en rectangles, couche par couche, et le tour des tubes. */
	private final List<int[]> rail, tube, core;
	private final List<float[]> walls;

	private SignLayout(List<double[][]> strokes, boolean whole, int width) {
		this.width = width;
		int count = 0;
		for (double[][] stroke : strokes) {
			count += stroke.length - 1;
		}
		segments = new float[count * 4];
		float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
		int at = 0;
		for (double[][] stroke : strokes) {
			for (int i = 0; i + 1 < stroke.length; i++) {
				segments[at++] = (float) stroke[i][0];
				segments[at++] = (float) stroke[i][1];
				segments[at++] = (float) stroke[i + 1][0];
				segments[at++] = (float) stroke[i + 1][1];
			}
			for (double[] point : stroke) {
				low = Math.min(low, (float) point[0]);
				high = Math.max(high, (float) point[0]);
			}
		}
		this.whole = whole;
		left = Math.min(low, high);
		right = Math.max(low, high);
		near = near();
		glow = glow();
		rail = drawing(RAIL).rectangles();
		tube = drawing(TUBE).rectangles();
		core = drawing(CORE).rectangles();
		walls = drawing(TUBE).outline();
	}

	private NeonDrawing drawing(float thick) {
		return new NeonDrawing(0, 0, width, P, (u, v) -> near(u, v) < thick);
	}

	List<int[]> rail() {
		return rail;
	}

	List<int[]> tube() {
		return tube;
	}

	List<int[]> core() {
		return core;
	}

	List<float[]> walls() {
		return walls;
	}

	private float[] near() {
		float[] near = new float[width * P];
		Arrays.fill(near, 99);
		for (int i = 0; i < segments.length; i += 4) {
			float ax = segments[i], ay = segments[i + 1], dx = segments[i + 2] - ax, dy = segments[i + 3] - ay, length = dx * dx + dy * dy;
			int u0 = Math.max(0, (int) (Math.min(ax, ax + dx) - RAIL - 0.5F)), u1 = Math.min(width - 1, (int) (Math.max(ax, ax + dx) + RAIL + 0.5F));
			int v0 = Math.max(0, (int) (Math.min(ay, ay + dy) - RAIL - 0.5F)), v1 = Math.min(P - 1, (int) (Math.max(ay, ay + dy) + RAIL + 0.5F));
			for (int v = v0; v <= v1; v++) {
				for (int u = u0; u <= u1; u++) {
					float px = u + 0.5F - ax, py = v + 0.5F - ay, t = length < 1e-6F ? 0 : Math.clamp((px * dx + py * dy) / length, 0, 1);
					px -= t * dx;
					py -= t * dy;
					near[v * width + u] = Math.min(near[v * width + u], (float) Math.sqrt(px * px + py * py));
				}
			}
		}
		return near;
	}

	/** Chaque pixel de cœur éclaire autour de lui ; plusieurs tubes serrés ne dépassent jamais la force d'un seul de près. Le bord de la grille reste noir. */
	private float[] glow() {
		int columns = width / CELL + 2 * SPILL + 1, rows = P / CELL + 2 * SPILL + 1;
		float[] glow = new float[columns * rows];
		for (int v = 0; v < P; v++) {
			for (int u = 0; u < width; u++) {
				if (near[v * width + u] >= CORE) {
					continue;
				}
				for (int j = 1; j < rows - 1; j++) {
					float dy = (j - SPILL) * CELL - v - 0.5F;
					for (int i = 1; i < columns - 1; i++) {
						float dx = (i - SPILL) * CELL - u - 0.5F, far = dx * dx + dy * dy;
						if (far < 500) {
							glow[j * columns + i] += (float) Math.exp(-far / 105);
						}
					}
				}
			}
		}
		for (int i = 0; i < glow.length; i++) {
			glow[i] = 1 - (float) Math.exp(-glow[i] * 0.075F);
		}
		return glow;
	}

	/** Où en est un pixel : dans le cœur, le tube, le rail, ou rien. */
	float near(int u, int v) {
		return u < 0 || v < 0 || u >= width || v >= P ? 99 : near[v * width + u];
	}

	/** La lueur au coin d'une case de {@link #CELL} pixels, de 0 à 1 ; la case 0 commence au bord de l'enseigne. */
	float glow(int i, int j) {
		return glow[(j + SPILL) * (width / CELL + 2 * SPILL + 1) + i + SPILL];
	}

	/** La distance du pixel au tube le plus proche. */
	float distance(float x, float y) {
		float best = 99 * 99;
		float[] s = segments;
		for (int i = 0; i < s.length; i += 4) {
			float dx = s[i + 2] - s[i], dy = s[i + 3] - s[i + 1], px = x - s[i], py = y - s[i + 1], length = dx * dx + dy * dy;
			float t = length < 1e-6F ? 0 : Math.clamp((px * dx + py * dy) / length, 0, 1);
			px -= t * dx;
			py -= t * dy;
			best = Math.min(best, px * px + py * py);
		}
		return (float) Math.sqrt(best);
	}

	/** Le mot d'exemple d'une enseigne vide. */
	static final String SAMPLE = "NÉON";
	private record Key(SignWords words, int blocks) {
	}

	/** Les derniers textes mis en place : les cases d'une même enseigne partagent leur calcul. */
	private static final Map<Key, SignLayout> LAST = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Key, SignLayout> eldest) {
			return size() > 64;
		}
	});

	/** Ce que montre une enseigne. */
	static SignLayout of(SignWords words, int blocks) {
		Key key = new Key(words, blocks);
		SignLayout layout = LAST.get(key);
		if (layout == null) {
			layout = of(words.text().isBlank() ? SAMPLE : words.text(), words.style(), blocks);
			LAST.put(key, layout);
		}
		return layout;
	}

	/** Un signe que les enseignes savent écrire ? */
	static boolean knows(int letter) {
		String plain = capitals(new String(Character.toChars(letter)));
		if (plain.isEmpty()) {
			return false;
		}
		for (char c : plain.toCharArray()) {
			if (c != ' ' && mark(c) < 0 && SignLetters.capital(c, false) == null) {
				return false;
			}
		}
		return mark(plain.charAt(0)) < 0;
	}

	/** Le texte tient-il en entier dans ce style ? */
	static boolean fits(String text, SignStyle style, int blocks) {
		return text.isBlank() || of(text, style, blocks).whole;
	}

	static SignLayout of(String text, SignStyle style, int blocks) {
		String shown = text.strip();
		for (boolean whole = true;; whole = false) {
			List<double[][]> strokes = style == SignStyle.SCRIPT ? script(shown, blocks) : capitals(shown, style, blocks);
			if (strokes != null) {
				if (style == SignStyle.FRAME) {
					strokes.add(frame(blocks * P));
				}
				return new SignLayout(strokes, whole, blocks * P);
			}
			shown = shown.substring(0, shown.offsetByCodePoints(shown.length(), -1)).strip();
		}
	}

	// ---------------------------------------------------------------- capitales

	/** Les accents, dans l'ordre : aigu, grave, circonflexe, tréma, tilde, cédille. */
	private static int mark(char c) {
		return "\u0301\u0300\u0302\u0308\u0303\u0327".indexOf(c);
	}

	private static String capitals(String text) {
		return Normalizer.normalize(text.replace('\u2019', '\''), Normalizer.Form.NFD).toUpperCase(Locale.ROOT).replace("Œ", "OE").replace("Æ", "AE");
	}

	/** Une lettre et ses accents. */
	private record Letter(SignLetters.Glyph glyph, int marks) {
	}

	private static List<Letter> letters(String text, boolean future) {
		List<Letter> letters = new ArrayList<>();
		for (char c : capitals(text).toCharArray()) {
			if (mark(c) >= 0) {
				if (!letters.isEmpty()) {
					Letter last = letters.removeLast();
					letters.add(new Letter(last.glyph, last.marks | 1 << mark(c)));
				}
			} else if (c == ' ') {
				letters.add(new Letter(null, 0));
			} else if (SignLetters.capital(c, future) != null) {
				letters.add(new Letter(SignLetters.capital(c, future), 0));
			}
		}
		return letters;
	}

	private static @Nullable List<double[][]> capitals(String text, SignStyle style, int blocks) {
		boolean future = style == SignStyle.FUTURE;
		int width = blocks * P, room = width - 2 * (future ? MARGIN : FRAMED), most = future ? 23 : 18;
		List<Letter> letters = letters(text, future);
		int marks = 0;
		for (Letter letter : letters) {
			marks |= letter.marks;
		}
		boolean over = (marks & 31) != 0, under = (marks & 32) != 0;
		for (int w = 20; w > 3; w--) {
			int gap = Math.max(5, Math.round(w * 0.5F)), total = -gap;
			for (Letter letter : letters) {
				total += (letter.glyph == null ? Math.max(1, w / 3) : (int) Math.round(letter.glyph.width() / 4 * w)) + gap;
			}
			if (total > room) {
				continue;
			}
			int high = (int) Math.min(most, Math.round(w * (future ? 2.0 : 2.6)));
			high = Math.max(high, future ? 16 : 14);
			// Les accents prennent leur place sur la hauteur des lettres.
			int above = over ? 6 : 0, below = under ? 4 : 0, limit = future ? 27 : 20;
			high = Math.min(high, limit - above - below);
			int x = (width - total) / 2, y = (P - high - above - below) / 2 + below;
			double bend = future ? Math.min(w / 2.6, 4) : Math.min(w / 2.0, 7);
			List<double[][]> strokes = new ArrayList<>();
			for (Letter letter : letters) {
				if (letter.glyph == null) {
					x += Math.max(1, w / 3) + gap;
					continue;
				}
				int wide = (int) Math.round(letter.glyph.width() / 4 * w);
				for (SignLetters.Stroke stroke : letter.glyph.strokes()) {
					double[][] points = new double[stroke.points().size()][];
					boolean[] sharp = new boolean[points.length];
					for (int i = 0; i < points.length; i++) {
						SignLetters.Point p = stroke.points().get(i);
						points[i] = new double[] {x + Math.round(p.x() / 4 * w) + 0.5, y + Math.round(p.y() / 6 * (high - 1)) + 0.5};
						sharp[i] = p.sharp();
					}
					strokes.add(bent(points, sharp, stroke.closed(), bend, future ? 0 : 1, future));
				}
				accents(strokes, letter.marks, x + wide / 2 + 0.5, y + high + 3, y, 1);
				x += wide + gap;
			}
			return strokes;
		}
		return null;
	}

	/** Les accents d'une lettre centrée sur {@code x} : {@code top} est le bas de l'accent, {@code foot} le pied de la lettre. */
	private static void accents(List<double[][]> strokes, int marks, double x, double top, double foot, double size) {
		for (int mark = 0; mark < 6; mark++) {
			if ((marks >> mark & 1) == 0) {
				continue;
			}
			double y = top - 0.5, s = size;
			switch (mark) {
				case 0 -> strokes.add(new double[][] {{x - s, y}, {x + 2 * s, y + 2 * s}});
				case 1 -> strokes.add(new double[][] {{x - 2 * s, y + 2 * s}, {x + s, y}});
				case 2 -> strokes.add(new double[][] {{x - 3 * s, y}, {x, y + 2 * s}, {x + 3 * s, y}});
				case 3 -> {
					strokes.add(new double[][] {{x - 3 * s, y + s}, {x - 3 * s, y + s + 0.1}});
					strokes.add(new double[][] {{x + 3 * s, y + s}, {x + 3 * s, y + s + 0.1}});
				}
				case 4 -> strokes.add(new double[][] {{x - 3 * s, y}, {x - s, y + 1.5 * s}, {x + s, y + 0.5 * s}, {x + 3 * s, y + 2 * s}});
				default -> strokes.add(new double[][] {{x, foot + 0.5}, {x, foot - 1.5 * s}, {x - 2 * s, foot - 3 * s}});
			}
		}
	}

	private static double[][] frame(int width) {
		double a = FRAME, b = width - FRAME, c = P - FRAME;
		return bent(new double[][] {{a, a}, {a, c}, {b, c}, {b, a}}, new boolean[4], true, FRAME_BEND, 0, false);
	}

	/** Un tracé dont les angles sont arrondis, ou coupés pour le style futuriste. */
	private static double[][] bent(double[][] points, boolean[] sharp, boolean closed, double bend, double hard, boolean cut) {
		List<double[]> out = new ArrayList<>();
		int n = points.length;
		for (int i = 0; i < n; i++) {
			double[] a = points[i];
			if (!closed && (i == 0 || i == n - 1)) {
				out.add(a);
				continue;
			}
			double[] before = points[(i + n - 1) % n], after = points[(i + 1) % n];
			double db = Math.hypot(before[0] - a[0], before[1] - a[1]), da = Math.hypot(after[0] - a[0], after[1] - a[1]);
			double k = Math.min(sharp[i] ? hard : bend, Math.min(db, da) / 2);
			if (k < 0.05) {
				out.add(a);
				continue;
			}
			double[] b = {a[0] + (before[0] - a[0]) / db * k, a[1] + (before[1] - a[1]) / db * k};
			double[] c = {a[0] + (after[0] - a[0]) / da * k, a[1] + (after[1] - a[1]) / da * k};
			if (cut) {
				out.add(b);
				out.add(c);
				continue;
			}
			for (int step = 0; step <= 6; step++) {
				double t = step / 6.0, p = (1 - t) * (1 - t), q = 2 * t * (1 - t), r = t * t;
				double mx = a[0] * 0.82 + (b[0] + c[0]) * 0.09, my = a[1] * 0.82 + (b[1] + c[1]) * 0.09;
				out.add(new double[] {p * b[0] + q * mx + r * c[0], p * b[1] + q * my + r * c[1]});
			}
		}
		if (closed) {
			out.add(out.getFirst());
		}
		return out.toArray(double[][]::new);
	}

	// ---------------------------------------------------------------- écriture attachée

	private static @Nullable List<double[][]> script(String text, int blocks) {
		// Un mot tout en capitales s'écrit en petites lettres : des capitales ne s'attachent pas.
		String plain = text.codePoints().filter(Character::isLetter).count() > 1 && text.equals(text.toUpperCase(Locale.ROOT)) ? text.toLowerCase(Locale.ROOT) : text;
		plain = Normalizer.normalize(plain.replace('\u2019', '\''), Normalizer.Form.NFD).replace("œ", "oe").replace("æ", "ae").replace("Œ", "Oe").replace("Æ", "Ae");
		List<double[][]> strokes = new ArrayList<>();
		double x = 0;
		for (int i = 0; i < plain.length(); i++) {
			char c = plain.charAt(i);
			if (mark(c) >= 0) {
				continue;
			}
			int marks = 0;
			for (int j = i + 1; j < plain.length() && mark(plain.charAt(j)) >= 0; j++) {
				marks |= 1 << mark(plain.charAt(j));
			}
			SignLetters.Glyph glyph = SignLetters.script(c);
			if (glyph != null) {
				for (SignLetters.Stroke stroke : glyph.strokes()) {
					strokes.add(curve(stroke, x));
				}
				double middle = x + (c == 'i' ? 0.8 : c == 'c' ? 1.8 : 2);
				if ((c == 'i' || c == 'j') && (marks & 31) == 0) {
					double at = x + (c == 'i' ? 0.8 : 1.2);
					strokes.add(new double[][] {{at, 4.7}, {at, 4.75}});
				}
				accents(strokes, marks, middle, 4.8, 0, 0.42);
				x += glyph.width() - 0.3;
			} else if (c == ' ') {
				x += 2.2;
			} else if (SignLetters.capital(Character.toUpperCase(c), false) != null) {
				// Une capitale, un chiffre ou un signe : le dessin rond, sans l'attacher.
				glyph = SignLetters.capital(Character.toUpperCase(c), false);
				for (SignLetters.Stroke stroke : glyph.strokes()) {
					double[][] points = new double[stroke.points().size()][];
					boolean[] sharp = new boolean[points.length];
					for (int k = 0; k < points.length; k++) {
						SignLetters.Point p = stroke.points().get(k);
						points[k] = new double[] {x + 0.4 + p.x() * 0.8, p.y() * 0.95};
						sharp[k] = p.sharp();
					}
					strokes.add(bent(points, sharp, stroke.closed(), 1.7, 0.3, false));
				}
				accents(strokes, marks, x + 0.4 + glyph.width() * 0.4, 7.3, 0, 0.42);
				x += glyph.width() * 0.8 + 1.5;
			}
		}
		if (strokes.isEmpty()) {
			return strokes;
		}
		double x0 = 99, x1 = -99, y0 = 99, y1 = -99;
		for (double[][] stroke : strokes) {
			for (double[] point : stroke) {
				x0 = Math.min(x0, point[0]);
				x1 = Math.max(x1, point[0]);
				y0 = Math.min(y0, point[1]);
				y1 = Math.max(y1, point[1]);
			}
		}
		double size = Math.min(LARGEST_SCRIPT, Math.min((blocks * P - 2 * MARGIN) / (x1 - x0), (P - 6) / (y1 - y0)));
		if (size < SMALLEST_SCRIPT) {
			return null;
		}
		double left = blocks * P / 2.0 - (x0 + x1) / 2 * size, foot = P / 2.0 - (y0 + y1) / 2 * size;
		for (double[][] stroke : strokes) {
			for (double[] point : stroke) {
				point[0] = left + point[0] * size;
				point[1] = foot + point[1] * size;
			}
		}
		return strokes;
	}

	/** Une courbe douce qui passe par tous les points. */
	private static double[][] curve(SignLetters.Stroke stroke, double x) {
		List<SignLetters.Point> points = stroke.points();
		int n = points.size();
		double[][] p = new double[n + 2][];
		for (int i = 0; i < n; i++) {
			p[i + 1] = new double[] {x + points.get(i).x(), points.get(i).y()};
		}
		if (n < 3) {
			return new double[][] {p[1], p[2]};
		}
		p[0] = new double[] {2 * p[1][0] - p[2][0], 2 * p[1][1] - p[2][1]};
		p[n + 1] = new double[] {2 * p[n][0] - p[n - 1][0], 2 * p[n][1] - p[n - 1][1]};
		int steps = 6;
		double[][] out = new double[(n - 1) * steps + 1][];
		for (int i = 0; i < n - 1; i++) {
			for (int step = 0; step < steps; step++) {
				double t = step / (double) steps;
				out[i * steps + step] = new double[2];
				for (int k = 0; k < 2; k++) {
					double a = p[i][k], b = p[i + 1][k], c = p[i + 2][k], d = p[i + 3][k];
					out[i * steps + step][k] = 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
				}
			}
		}
		out[(n - 1) * steps] = p[n].clone();
		return out;
	}
}
