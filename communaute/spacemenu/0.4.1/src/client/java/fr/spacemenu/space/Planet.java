package fr.spacemenu.space;

import java.util.Random;

/**
 * Une planète carrée : un cube de 8 × 8 gros pixels par face, dans les teintes d'une seule couleur,
 * entouré d'une coque lumineuse. Les positions sont en fractions de l'écran, la taille en part de sa hauteur.
 */
public record Planet(float x, float y, float size, float depth, int[] tones, int glow, float spinX, float spinY, float tilt, int[][][] faces,
	float driftX, float driftY) {
	public static final int PIXELS = 8;

	public static Planet of(float x, float y, float size, float depth, int glow, float spinX, float spinY, float tilt, long seed, int... tones) {
		return new Planet(x, y, size, depth, tones, glow, spinX, spinY, tilt, paint(tones, seed), 0.0F, 0.0F);
	}

	/** Le même objet, qui traverse lentement l'écran (fractions de l'écran par seconde) et revient de l'autre côté. */
	public Planet drifting(float dx, float dy) {
		return new Planet(x, y, size, depth, tones, glow, spinX, spinY, tilt, faces, dx, dy);
	}

	/** Taches douces, comme des continents ou des nuages, sans texture de bloc. */
	private static int[][][] paint(int[] tones, long seed) {
		Random random = new Random(seed);
		int[][][] faces = new int[6][PIXELS][PIXELS];
		for (int f = 0; f < 6; f++) {
			float[][] grid = new float[PIXELS][PIXELS];
			for (int i = 0; i < 4; i++) {
				float cx = random.nextFloat() * PIXELS;
				float cy = random.nextFloat() * PIXELS;
				float r = 1.5F + random.nextFloat() * 2.0F;
				for (int y = 0; y < PIXELS; y++) {
					for (int x = 0; x < PIXELS; x++) {
						grid[y][x] += Math.max(0.0F, 1.0F - (float) Math.hypot(x - cx, y - cy) / r);
					}
				}
			}
			for (int y = 0; y < PIXELS; y++) {
				for (int x = 0; x < PIXELS; x++) {
					float v = grid[y][x] + (random.nextFloat() - 0.5F) * 0.3F;
					faces[f][y][x] = tones[Math.clamp((int) (v * tones.length * 0.8F), 0, tones.length - 1)];
				}
			}
		}
		return faces;
	}
}
