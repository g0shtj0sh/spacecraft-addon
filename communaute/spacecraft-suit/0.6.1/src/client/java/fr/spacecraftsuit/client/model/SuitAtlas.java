package fr.spacecraftsuit.client.model;

import com.mojang.blaze3d.platform.NativeImage;
import fr.spacecraftsuit.Finish;
import java.util.Random;

/**
 * Peint la texture du scaphandre : chaque face reçoit sa propre surface en niveaux de gris
 * (bords éclairés, ombre en bas, grain, rivets), que la couleur choisie vient teinter.
 * Il y a une image par finition, toutes découpées pareil : changer de finition, c'est changer d'image.
 */
final class SuitAtlas {
	private static final int WIDTH = 1024;
	private static final int HEIGHT = 2048;
	/** Pixels de texture par unité de modèle : deux fois la finesse d'un skin. */
	private static final int DENSITY = 2;

	private final NativeImage[] images = new NativeImage[Finish.ALL.length];
	private final Random random = new Random(20L);
	private int x;
	private int y;
	private int shelf;

	SuitAtlas() {
		for (int i = 0; i < images.length; i++) {
			images[i] = new NativeImage(WIDTH, HEIGHT, true);
		}
	}

	NativeImage image(Finish finish) {
		return images[finish.ordinal()];
	}

	int usedHeight() {
		return y + shelf;
	}

	/** Renvoie u0, v0, u1, v1. */
	float[] paint(Material material, float width, float height, boolean underside) {
		int w = Math.max(1, Math.round(width * DENSITY));
		int h = Math.max(1, Math.round(height * DENSITY));
		if (x + w + 1 > WIDTH) {
			x = 0;
			y += shelf;
			shelf = 0;
		}
		if (y + h > HEIGHT) {
			throw new IllegalStateException("Texture du scaphandre pleine");
		}
		float seed = random.nextFloat() * 1000.0F;
		for (int py = 0; py < h; py++) {
			for (int px = 0; px < w; px++) {
				int base = shade(material, px, py, w, h) - (underside ? 40 : 0);
				boolean painted = material == Material.MAIN || material == Material.DETAIL;
				for (Finish finish : Finish.ALL) {
					int g = Math.clamp(painted ? finished(finish, material, base, px, py, w, h, seed) : base, 0, 255);
					image(finish).setPixel(x + px, y + py, 0xFF000000 | g << 16 | g << 8 | g);
				}
			}
		}
		float[] uv = {(float) x / WIDTH, (float) y / HEIGHT, (float) (x + w) / WIDTH, (float) (y + h) / HEIGHT};
		x += w + 1;
		shelf = Math.max(shelf, h + 1);
		return uv;
	}

	private int shade(Material material, int px, int py, int w, int h) {
		boolean top = py == 0;
		boolean left = px == 0;
		boolean bottom = py == h - 1;
		boolean right = px == w - 1;
		boolean thin = w < 4 || h < 4;
		int grain = random.nextInt(9) - 4;
		return switch (material) {
			case GLOW, FLAME, EYES -> 255;
			// Deux reflets en diagonale sur la vitre.
			case GLASS -> {
				int diagonal = Math.floorMod(px + py, 22);
				yield diagonal < 3 || diagonal == 5 ? 255 : 205;
			}
			case FABRIC -> 205 + grain * 2 + (py % 3 == 0 ? -45 : 0) + (bottom && !thin ? -25 : 0);
			case METAL -> 215 + grain * 2 + (top || left ? 35 : 0) + (bottom || right ? -45 : 0);
			case MAIN, DETAIL -> {
				int value = 226 + grain - 14 * py / h;
				if (thin) {
					yield value;
				}
				if (top || left) {
					yield value + 24;
				}
				if (bottom || right) {
					yield value - 48;
				}
				boolean rivet = w >= 9 && h >= 7 && (px == 2 || px == w - 3) && (py == 2 || py == h - 3);
				yield rivet ? value - 60 : value;
			}
		};
	}

	private int finished(Finish finish, Material material, int base, int px, int py, int w, int h, float seed) {
		return switch (finish) {
			case MATTE -> base;
			// Reflet large et net, comme une tôle polie.
			case METAL -> {
				float across = (px + py * 0.6F) / (w + h * 0.6F);
				float shine = Math.max(0.0F, 1.0F - Math.abs(across - 0.38F) * 5.0F);
				yield Math.round(base * 0.74F + 95.0F * shine + (py % 2 == 0 ? 5 : -5));
			}
			// Peinture écaillée sur les bords, taches et rayures ailleurs.
			case WORN -> {
				boolean edge = px < 2 || py < 2 || px >= w - 2 || py >= h - 2;
				float dirt = noise(px * 0.35F, py * 0.35F, seed);
				int value = base - Math.round(70 * Math.max(0.0F, dirt - 0.35F));
				if (random.nextFloat() < (edge ? 0.30F : 0.03F)) {
					value -= 80;
				}
				yield Math.floorMod(px * 2 + py + (int) seed, 37) == 0 && dirt > 0.4F ? value + 45 : value;
			}
			// Trois tons de la même couleur ; les détails restent unis pour garder du contraste.
			case CAMO -> {
				if (material == Material.DETAIL) {
					yield base;
				}
				float patch = noise(px * 0.22F, py * 0.30F, seed);
				yield Math.round(base * (patch > 0.58F ? 0.42F : patch > 0.42F ? 0.70F : 1.0F));
			}
		};
	}

	/** Bruit doux entre 0 et 1. */
	private static float noise(float px, float py, float seed) {
		int ix = (int) Math.floor(px);
		int iy = (int) Math.floor(py);
		float fx = px - ix;
		float fy = py - iy;
		float top = hash(ix, iy, seed) * (1 - fx) + hash(ix + 1, iy, seed) * fx;
		float bottom = hash(ix, iy + 1, seed) * (1 - fx) + hash(ix + 1, iy + 1, seed) * fx;
		return top * (1 - fy) + bottom * fy;
	}

	private static float hash(int ix, int iy, float seed) {
		int n = ix * 374761393 + iy * 668265263 + (int) (seed * 1000) * 1274126177;
		n = (n ^ n >>> 13) * 1274126177;
		return ((n ^ n >>> 16) & 0xFFFF) / 65535.0F;
	}
}
