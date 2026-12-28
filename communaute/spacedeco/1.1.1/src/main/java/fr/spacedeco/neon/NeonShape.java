package fr.spacedeco.neon;

import static fr.spacedeco.neon.NeonPath.across;
import static fr.spacedeco.neon.NeonPath.along;
import static fr.spacedeco.neon.NeonPath.circle;
import static fr.spacedeco.neon.NeonPath.disc;
import static fr.spacedeco.neon.NeonPath.slant;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/**
 * Toutes les formes de néons. 32 pixels par bloc, vues de face : u vers la droite, v vers le haut. Les traits qui arrivent au milieu
 * d'un côté se raccordent au bloc suivant. Les deux premières regardent leurs voisines et prennent toutes seules la bonne forme.
 */
public enum NeonShape implements StringRepresentable {
	AUTO(Kind.AUTO, false), AUTO_ROUND(Kind.AUTO, true),

	LINE(at(16, 16), across(0, 32, 16)),
	END(ends(at(6, 16), 16, 16, 0), across(0, 16, 16)),
	SHORT(ends(at(16, 16), 23, 16, 0, 9, 16, 1), across(9, 23, 16)),
	DOUBLE(at(16, 9, 16, 23), across(0, 32, 9), across(0, 32, 23)),
	EDGE(at(16, 4), across(0, 32, 4)),
	DIAGONAL(over(at(16, 16)), slant(0, 0, 32, 32)),
	DOT(wide(at(16, 16)), disc(16, 16, 4)),

	CORNER(at(16, 16), across(0, 16, 16), along(0, 16, 16)),
	HALF_CORNER(over(at(16, 16)), along(0, 16, 16), slant(16, 16, 32, 32), disc(16, 16, 0)),
	TIP(over(at(16, 16)), slant(0, 0, 16, 16), slant(16, 16, 32, 0), disc(16, 16, 0)),
	EDGE_CORNER(at(4, 4), across(4, 32, 4), along(4, 32, 4)),
	SQUARE(at(6, 6, 26, 6, 6, 26, 26, 26), across(6, 26, 6), across(6, 26, 26), along(6, 26, 6), along(6, 26, 26)),

	CURVE(at(11.31F, 11.31F), circle(0, 0, 16)),
	CURVE_2(cells(2, 2, at(34, 34, 46, 14, 14, 46)), circle(0, 0, 48)),
	CURVE_3(cells(3, 3, at(56.5F, 56.5F, 77, 21, 21, 77)), circle(0, 0, 80)),
	U_TURN(cells(2, 1, at(20.7F, 11.3F, 43.3F, 11.3F)), circle(32, 0, 16)),
	WAVE(at(16, 16), NeonPath.wave()),
	RING(at(8.6F, 8.6F, 23.4F, 8.6F, 8.6F, 23.4F, 23.4F, 23.4F), circle(16, 16, 10.5F)),
	RING_2(cells(2, 2, at(15, 15, 49, 15, 15, 49, 49, 49)), circle(32, 32, 24)),

	TEE(at(16, 16), across(0, 32, 16), along(0, 16, 16)),
	CROSS(at(16, 16), across(0, 32, 16), along(0, 32, 16)),
	TEE_ROUND(at(16, 16), across(0, 32, 16), circle(0, 0, 16), circle(32, 0, 16)),
	CROSS_ROUND(at(11.31F, 11.31F, 20.69F, 20.69F), circle(0, 0, 16), circle(32, 0, 16), circle(0, 32, 16), circle(32, 32, 16)),
	X(over(at(16, 16)), slant(0, 0, 32, 32), slant(32, 0, 0, 32)),
	STAR(over(at(16, 16)), across(0, 32, 16), along(0, 32, 16), slant(0, 0, 32, 32), slant(32, 0, 0, 32)),
	ROUNDABOUT(at(9.6F, 9.6F, 22.4F, 22.4F), circle(16, 16, 9), across(0, 7, 16), across(25, 32, 16), along(0, 7, 16), along(25, 32, 16)),

	INNER(Kind.INNER, false), INNER_ROUND(Kind.INNER, true), OUTER(Kind.OUTER, false), OUTER_ROUND(Kind.OUTER, true), PLUG(Kind.PLUG, false),

	SIGN_2(Kind.SIGN, false, cells(2, 1, at())), SIGN_3(Kind.SIGN, false, cells(3, 1, at()));

	/** Ce qu'une forme a de particulier : à plat, dans un coin de pièce, autour d'un angle, dans le mur, raccordée toute seule, ou écrite par le joueur. */
	public enum Kind { FLAT, INNER, OUTER, PLUG, AUTO, SIGN }

	/** Les à-côtés d'un tracé : pattes, bouts, taille en cases et débord. */
	private record Fit(float[] clips, int[] ends, int w, int h, int over, int wide) {
	}

	/** Pixels par bloc. */
	public static final int P = 32;
	public static final Codec<NeonShape> CODEC = StringRepresentable.fromEnum(NeonShape::values);

	public final Kind kind;
	/** Ses angles sont arrondis (formes de coin et automatiques). */
	public final boolean round;
	/** Taille en cases. */
	public final int w, h;
	/** Dépasse un peu de sa case, pour que deux diagonales se touchent par le coin. */
	public final int over;
	/** Des pattes plus larges, pour le point. */
	public final int wide;
	/** Milieu de chaque patte, deux par deux. */
	public final float[] clips;
	/** Embouts, trois par trois : u, v, et 1 s'il ferme le côté gauche. */
	public final int[] ends;
	private final NeonPath[] paths;

	NeonShape(Kind kind, boolean round) {
		this(kind, round, at());
	}

	NeonShape(Fit fit, NeonPath... paths) {
		this(Kind.FLAT, false, fit, paths);
	}

	NeonShape(Kind kind, boolean round, Fit fit, NeonPath... paths) {
		this.kind = kind;
		this.round = round;
		this.w = fit.w;
		this.h = fit.h;
		this.over = fit.over;
		this.wide = fit.wide;
		this.clips = fit.clips;
		this.ends = fit.ends;
		this.paths = paths;
	}

	private static Fit at(float... clips) {
		return new Fit(clips, new int[0], 1, 1, 0, 0);
	}

	private static Fit ends(Fit fit, int... ends) {
		return new Fit(fit.clips, ends, fit.w, fit.h, fit.over, fit.wide);
	}

	private static Fit cells(int w, int h, Fit fit) {
		return new Fit(fit.clips, fit.ends, w, h, fit.over, fit.wide);
	}

	private static Fit over(Fit fit) {
		return new Fit(fit.clips, fit.ends, fit.w, fit.h, 3, fit.wide);
	}

	private static Fit wide(Fit fit) {
		return new Fit(fit.clips, fit.ends, fit.w, fit.h, fit.over, 4);
	}

	/** Distance d'un point au milieu du tube, pour une forme à plat. */
	public float distance(float u, float v) {
		float best = NeonPath.FAR;
		for (NeonPath path : paths) {
			best = Math.min(best, path.at(u, v));
		}
		return best;
	}

	public boolean auto() {
		return kind == Kind.AUTO;
	}

	public boolean single() {
		return w == 1 && h == 1;
	}

	/** Le tube passe-t-il dans cette case ? */
	public boolean touches(int cu, int cv) {
		return bounds(cu, cv) != null;
	}

	/** Le rectangle occupé dans une case (u0, v0, u1, v1), ou null si le tube n'y passe pas. */
	public int[] bounds(int cu, int cv) {
		if (kind == Kind.SIGN) {
			return new int[] {0, 0, P, P};
		}
		int u0 = P, v0 = P, u1 = 0, v1 = 0;
		for (int v = 0; v < P; v++) {
			for (int u = 0; u < P; u++) {
				if (distance(cu * P + u + 0.5F, cv * P + v + 0.5F) < 3.1F) {
					u0 = Math.min(u0, u);
					v0 = Math.min(v0, v);
					u1 = Math.max(u1, u + 1);
					v1 = Math.max(v1, v + 1);
				}
			}
		}
		return u1 == 0 ? null : new int[] {u0, v0, u1, v1};
	}

	/** Les côtés (droite 1, haut 2, gauche 4, bas 8) où le tube arrive au milieu : on peut s'y raccorder. */
	public int openSides(int cu, int cv) {
		if (kind != Kind.FLAT) {
			return kind == Kind.AUTO ? 15 : kind == Kind.OUTER ? 5 : kind == Kind.SIGN ? 0 : 4;
		}
		float u = cu * P, v = cv * P;
		return (distance(u + 31.5F, v + 16) < 1.2F ? 1 : 0) | (distance(u + 16, v + 31.5F) < 1.2F ? 2 : 0)
			| (distance(u + 0.5F, v + 16) < 1.2F ? 4 : 0) | (distance(u + 16, v + 0.5F) < 1.2F ? 8 : 0);
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
