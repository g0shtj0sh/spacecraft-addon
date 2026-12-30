package fr.scaddons.creatif.client.depanneur;

import java.util.List;

/** L'hologramme d'un bloc : chaque face du modèle découpée en bandes d'une seule teinte, d'après sa texture. Sans rien du jeu. */
public final class Holo {
	private Holo() {}

	/** Découpe au plus par côté, et nombre de teintes. */
	public static final int PAS = 8, TONS = 5;

	/** {@code p} : 4 coins (x, y, z) dans la case. {@code n} : vers l'extérieur de la face. */
	public record Bande(float[] p, float[] n, int ton) {}
	public interface Texel { int argb(float u, float v); }

	/** {@code p} : les 4 coins de la face, dans l'ordre du jeu. {@code uv} : les mêmes en points de sa texture. */
	public static void decouper(float[] p, float[] uv, Texel t, List<Bande> sortie) {
		float[] a = {p[3] - p[0], p[4] - p[1], p[5] - p[2]}, b = {p[9] - p[0], p[10] - p[1], p[11] - p[2]};
		float[] n = {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
		// Les rangs montent le long du côté le plus vertical : les bandes restent couchées, comme les rayures de la maquette.
		boolean debout = Math.abs(a[1]) >= Math.abs(b[1]);
		int bas = debout ? 1 : 3, cote = debout ? 3 : 1;
		int rangs = pas(uv, 0, bas, cote, 2), cols = pas(uv, 0, cote, bas, 2);
		for (int r = 0; r < rangs; r++) {
			int debut = 0, ton = ton(uv, bas, cote, (r + .5F) / rangs, .5F / cols, t);
			for (int c = 1; c <= cols; c++) {
				int suivant = c < cols ? ton(uv, bas, cote, (r + .5F) / rangs, (c + .5F) / cols, t) : -2;
				if (suivant == ton) continue;
				if (ton >= 0) {
					float[] q = new float[12];
					float u0 = (float) r / rangs, u1 = (float) (r + 1) / rangs, v0 = (float) debut / cols, v1 = (float) c / cols;
					for (int k = 0; k < 3; k++) {
						q[k] = entre(p, 3, k, bas, cote, u0, v0);
						q[3 + k] = entre(p, 3, k, bas, cote, u1, v0);
						q[6 + k] = entre(p, 3, k, bas, cote, u1, v1);
						q[9 + k] = entre(p, 3, k, bas, cote, u0, v1);
					}
					sortie.add(new Bande(q, n, ton));
				}
				debut = c;
				ton = suivant;
			}
		}
	}

	/** Coin 0, plus {@code u} vers le coin {@code bas}, plus {@code v} vers le coin {@code cote}, corrigé si la face n'est pas un parallélogramme. */
	private static float entre(float[] t, int pas, int k, int bas, int cote, float u, float v) {
		float o = t[k], a = t[bas * pas + k], b = t[cote * pas + k], d = t[2 * pas + k];
		return o + (a - o) * u + (b - o) * v + (d - a - b + o) * u * v;
	}

	private static int pas(float[] uv, int i, int vers, int autre, int oppose) {
		double l = Math.max(Math.hypot(uv[vers * 2] - uv[i], uv[vers * 2 + 1] - uv[i + 1]), Math.hypot(uv[oppose * 2] - uv[autre * 2], uv[oppose * 2 + 1] - uv[autre * 2 + 1]));
		return (int) Math.clamp(Math.round(l), 1, PAS);
	}

	/** Teinte de 0 à {@link #TONS} - 1, ou -1 si le point est vide. */
	private static int ton(float[] uv, int bas, int cote, float u, float v, Texel t) {
		int c = t.argb(entre(uv, 2, 0, bas, cote, u, v), entre(uv, 2, 1, bas, cote, u, v));
		if ((c >>> 24) < 26) return -1;
		float gris = Math.min(1, ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) * .4F / 255);
		return Math.round(gris * (TONS - 1));
	}
}
