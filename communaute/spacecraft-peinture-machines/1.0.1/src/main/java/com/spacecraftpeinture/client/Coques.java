// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraftpeinture.Peinture;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Textures à peindre, calculées au chargement à partir de celles de SpaceCraft (ou du pack qui les remplace) ; aucune n'est livrée avec
 * l'addon. Seule la carrosserie prend la couleur, comme sur un vrai engin : cadres noirs, grilles, joints, ventilateurs, tuyères, voyants,
 * écrans et bandes de danger restent d'origine, sinon la machine ne serait plus qu'un bloc uni. Chaque pixel est rangé d'après sa clarté et
 * sa saturation, et trois textures en sortent :
 * <ul>
 *   <li>{@code coque/} : la carrosserie en gris clair, à teinter, joints et rivets marqués, arêtes éclairées en haut à gauche ;</li>
 *   <li>{@code details/} : les seuls pixels gardés, posés par-dessus la teinte ;</li>
 *   <li>{@code relief/} : les mêmes et les joints de la tôle, posés par-dessus une finition, qui les recouvrirait.</li>
 * </ul>
 * Une texture de 16 pixels en donne de 32, la finesse des finitions du mod : ses arêtes font ainsi un demi-pixel d'origine.
 */
public record Coques(String exclues, String gardees, List<String> claires, List<String> mixtes, List<String> entieres) implements SpriteSource {
	public static final MapCodec<Coques> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Codec.STRING.fieldOf("exclues").forGetter(Coques::exclues),
		Codec.STRING.fieldOf("gardees").forGetter(Coques::gardees),
		Codec.STRING.listOf().fieldOf("claires").forGetter(Coques::claires),
		Codec.STRING.listOf().fieldOf("mixtes").forGetter(Coques::mixtes),
		Codec.STRING.listOf().fieldOf("entieres").forGetter(Coques::entieres)
	).apply(i, Coques::new));

	private static final Logger LOGGER = LoggerFactory.getLogger(Peinture.ID);
	private static final String SOURCE = "spacecraft";
	/** Clarté visée pour le gris courant d'une carrosserie, de 0 à 1 : celle des armures peintes du mod. */
	private static final double TARGET = 0.82;
	/** Clarté, de 0 à 255, sous laquelle un pixel est une pièce sombre : grande machine à coque claire, ou bloc à panneaux gris moyen. */
	private static final int DARK = 96, DARKER = 64;
	/** Côté, en pixels, d'une texture calculée, sauf si celle d'origine est plus fine. */
	private static final int FINE = 32;
	/** Part de la clarté alentour sous laquelle un pixel est un joint de la tôle. */
	private static final double SEAM = 0.86;
	static final byte COQUE = 0, DETAIL = 1, VIDE = 2;
	/** Rangement des pixels, par texture d'origine ; relu à chaque rechargement. */
	private static final Map<Identifier, Plan> PLANS = new ConcurrentHashMap<>();

	/** Rangement des pixels d'une texture. */
	record Plan(int width, int height, byte[] pixels) {
		/** Nombre de pixels de chaque rang dans la zone, donnée en fractions de la texture. */
		int[] count(float u0, float v0, float u1, float v1) {
			int[] counts = new int[3];
			int left = Math.clamp((int) Math.floor(u0 * width + 0.01F), 0, width - 1), right = Math.clamp((int) Math.ceil(u1 * width - 0.01F), left + 1, width);
			int top = Math.clamp((int) Math.floor(v0 * height + 0.01F), 0, height - 1), bottom = Math.clamp((int) Math.ceil(v1 * height - 0.01F), top + 1, height);
			for (int y = top; y < bottom; y++) {
				for (int x = left; x < right; x++) {
					counts[pixels[y * width + x]]++;
				}
			}
			return counts;
		}
	}

	static @Nullable Plan plan(Identifier sprite) {
		return PLANS.get(sprite);
	}

	static Identifier sprite(String kind, Identifier source) {
		return Peinture.id(kind + "/" + source.getPath());
	}

	@Override
	public void run(ResourceManager manager, Output output) {
		PLANS.clear();
		Pattern skipped = Pattern.compile(exclues), kept = Pattern.compile(gardees);
		manager.listResources("textures/block", file -> file.getNamespace().equals(SOURCE) && file.getPath().endsWith(".png")
			&& file.getPath().indexOf('/', "textures/block/".length()) < 0).forEach((file, resource) -> {
				Identifier id = TEXTURE_ID_CONVERTER.fileToId(file);
				String name = id.getPath().substring("block/".length());
				if (!skipped.matcher(name).matches()) {
					add(id, resource, kept.matcher(name).matches(), output);
				}
			});
	}

	private void add(Identifier id, Resource resource, boolean kept, Output output) {
		int width, height;
		int[] source;
		try (InputStream stream = resource.open(); NativeImage image = NativeImage.read(stream)) {
			width = image.getWidth();
			height = image.getHeight();
			source = image.getPixels();
		} catch (IOException e) {
			LOGGER.warn("Texture {} illisible : elle sera teintée telle quelle", id, e);
			return;
		}
		if (width != height) {
			return; // Texture animée d'un pack : teintée telle quelle.
		}
		byte[] pixels = kept ? keep(source) : sort(source, width, claires.contains(id.getPath()), mixtes.contains(id.getPath()), entieres.contains(id.getPath()));
		PLANS.put(id, new Plan(width, height, pixels));
		if (kept) {
			return;
		}
		int[] lights = IntStream.range(0, source.length).filter(i -> pixels[i] == COQUE).map(i -> light(source[i])).sorted().toArray();
		double usual = lights.length == 0 ? 255.0 : Math.max(1, lights[lights.length / 2]);
		int scale = Math.max(1, FINE / width), size = width * scale;
		int[] hull = new int[size * size], details = new int[size * size], relief = new int[size * size];
		for (int i = 0; i < hull.length; i++) {
			int x = i % size, y = i / size, from = y / scale * width + x / scale;
			if (pixels[from] == DETAIL) {
				details[i] = source[from];
				relief[i] = source[from];
			}
			double shape = pixels[from] == COQUE ? light(source[from]) / around(source, pixels, width, from) : 1.0;
			if (shape < SEAM) {
				relief[i] = 0xFF000000 | Math.round(light(source[from]) * 0.3F) * 0x010101;
			}
			double edge = pixels[from] == COQUE ? edge(pixels, width, x, y, scale) : 1.0;
			hull[i] = source[from] & 0xFF000000 | hull(light(source[from]), usual, Math.pow(shape, 0.7) * edge) * 0x010101;
		}
		output.add(sprite("coque", id), new Image(sprite("coque", id), size, size, hull));
		output.add(sprite("details", id), new Image(sprite("details", id), size, size, details));
		output.add(sprite("relief", id), new Image(sprite("relief", id), size, size, relief));
	}

	/** Clarté moyenne de la carrosserie à deux pixels à la ronde : un joint y est plus sombre, un rivet plus clair. */
	private static double around(int[] source, byte[] pixels, int width, int at) {
		int sum = 0, count = 0;
		for (int y = Math.max(0, at / width - 2); y <= Math.min(width - 1, at / width + 2); y++) {
			for (int x = Math.max(0, at % width - 2); x <= Math.min(width - 1, at % width + 2); x++) {
				if (pixels[y * width + x] == COQUE) {
					sum += light(source[y * width + x]);
					count++;
				}
			}
		}
		return Math.max(1.0, (double) sum / count);
	}

	/** Arête d'un panneau peint contre une pièce gardée : éclairée en haut et à gauche, ombrée en bas et à droite. */
	private static double edge(byte[] pixels, int width, int x, int y, int scale) {
		if (kept(pixels, width, x, y - 1, scale) || kept(pixels, width, x - 1, y, scale)) {
			return 1.18;
		}
		return kept(pixels, width, x, y + 1, scale) || kept(pixels, width, x + 1, y, scale) ? 0.8 : 1.0;
	}

	private static boolean kept(byte[] pixels, int width, int x, int y, int scale) {
		return x >= 0 && y >= 0 && x < width * scale && y < width * scale && pixels[y / scale * width + x / scale] != COQUE;
	}

	/** Pixels calculés d'une texture, dont l'image n'est créée que si l'atlas la garde. */
	private record Image(Identifier id, int width, int height, int[] argb) implements DiscardableLoader {
		@Override
		public SpriteContents get(SpriteResourceLoader loader) {
			NativeImage image = new NativeImage(width, height, false);
			for (int i = 0; i < argb.length; i++) {
				image.setPixel(i % width, i / width, argb[i]);
			}
			return new SpriteContents(id, new FrameSize(width, height), image);
		}
	}

	/** Pièce mécanique : rien n'y est peint. */
	private static byte[] keep(int[] source) {
		byte[] pixels = new byte[source.length];
		for (int i = 0; i < source.length; i++) {
			pixels[i] = source[i] >>> 24 < 26 ? VIDE : DETAIL;
		}
		return pixels;
	}

	/**
	 * {@code clear} : seul le clair y est de la carrosserie, même s'il y est rare (bord d'une tuyère) ; {@code mixed} : de même, mais seulement
	 * en grande tôle ; {@code whole} : tout se peint, couleur d'origine comprise.
	 */
	private static byte[] sort(int[] source, int width, boolean clear, boolean mixed, boolean whole) {
		byte[] pixels = keep(source);
		int neutral = 0, bright = 0;
		for (int i = 0; i < source.length; i++) {
			if (pixels[i] == DETAIL && !colored(source[i])) {
				neutral++;
				bright += light(source[i]) >= DARK ? 1 : 0;
			}
		}
		int dark = clear || mixed || bright * 100 >= neutral * 45 ? DARK : DARKER;
		for (int i = 0; i < source.length; i++) {
			if (pixels[i] == DETAIL && (whole || !colored(source[i]) && light(source[i]) >= dark)) {
				pixels[i] = COQUE;
			}
		}
		clean(pixels, width, pixels.length / (mixed ? 8 : 100));
		return pixels;
	}

	/**
	 * Un rivet ou un reflet isolé sur une pièce sombre n'est pas de la carrosserie : peint, il ferait une tache. Sur une texture mixte (pièce
	 * sombre et grande tôle claire), les étiquettes non plus.
	 */
	private static void clean(byte[] pixels, int width, int least) {
		boolean[] seen = new boolean[pixels.length];
		int[] patch = new int[pixels.length];
		for (int start = 0; start < pixels.length; start++) {
			if (seen[start] || pixels[start] != COQUE) {
				continue;
			}
			int count = 1;
			patch[0] = start;
			seen[start] = true;
			for (int next = 0; next < count; next++) {
				// Les huit voisins : un croisillon en diagonale est d'un seul tenant.
				int x = patch[next] % width, y = patch[next] / width;
				for (int near = 0; near < 9; near++) {
					int nx = x + near % 3 - 1, ny = y + near / 3 - 1, other = ny * width + nx;
					if (nx >= 0 && nx < width && ny >= 0 && other < pixels.length && !seen[other] && pixels[other] == COQUE) {
						seen[other] = true;
						patch[count++] = other;
					}
				}
			}
			for (int i = 0; i < count && count < least; i++) {
				pixels[patch[i]] = DETAIL;
			}
		}
	}

	/** Voyant, écran, cuivre, bande jaune : nettement coloré. L'acier du mod, un peu bleuté, ne l'est pas. */
	private static boolean colored(int argb) {
		int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
		int max = Math.max(r, Math.max(g, b)), spread = max - Math.min(r, Math.min(g, b));
		return spread > 34 && spread * 100 > max * 34;
	}

	private static int light(int argb) {
		return ((argb >> 16 & 255) * 54 + (argb >> 8 & 255) * 183 + (argb & 255) * 19) >> 8;
	}

	/**
	 * Gris d'un pixel de carrosserie : son relief d'origine, ramené autour de {@link #TARGET}. L'acier moyen des petits blocs va du simple au
	 * double : son relief est adouci, sinon l'orange y tournerait au marron et le bleu au noir.
	 */
	private static int hull(int light, double usual, double detail) {
		double level = TARGET * Math.pow(Math.min(1.0, usual / 190.0), 0.15);
		return (int) Math.round(Math.min(1.0, level * Math.pow(light / usual, usual < 150 ? 0.5 : 0.9) * detail) * 255.0);
	}

	@Override
	public MapCodec<Coques> codec() {
		return CODEC;
	}
}
