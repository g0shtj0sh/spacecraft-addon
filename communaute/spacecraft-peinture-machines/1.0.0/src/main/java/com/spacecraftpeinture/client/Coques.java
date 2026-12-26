// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraftpeinture.Peinture;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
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
 * l'addon. La coque des machines est grise, leurs voyants, écrans et bandes de danger sont colorés : chaque pixel est rangé d'après sa
 * saturation, et trois textures en sortent :
 * <ul>
 *   <li>{@code coque/} : la coque en gris clair, à teinter ;</li>
 *   <li>{@code details/} : les seuls pixels colorés, posés par-dessus sans teinte ;</li>
 *   <li>{@code relief/} : les mêmes et les creux sombres (grilles, joints), posés sur une finition, qui remplace la coque.</li>
 * </ul>
 */
public record Coques(String exclues, List<String> entieres) implements SpriteSource {
	public static final MapCodec<Coques> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Codec.STRING.fieldOf("exclues").forGetter(Coques::exclues),
		Codec.STRING.listOf().fieldOf("entieres").forGetter(Coques::entieres)
	).apply(i, Coques::new));

	private static final Logger LOGGER = LoggerFactory.getLogger(Peinture.ID);
	private static final String SOURCE = "spacecraft";
	/** Clarté visée pour le gris courant d'une coque, de 0 à 1. */
	private static final double TARGET = 0.74;
	static final byte COQUE = 0, CREUX = 1, DETAIL = 2, VIDE = 3;
	/** Rangement des pixels, par texture d'origine ; relu à chaque rechargement. */
	private static final Map<Identifier, Plan> PLANS = new ConcurrentHashMap<>();

	/** Rangement des pixels d'une texture. */
	record Plan(int width, int height, byte[] pixels) {
		/** Nombre de pixels de chaque rang dans la zone, donnée en fractions de la texture. */
		int[] count(float u0, float v0, float u1, float v1) {
			int[] counts = new int[4];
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
		Pattern skipped = Pattern.compile(exclues);
		manager.listResources("textures/block", file -> file.getNamespace().equals(SOURCE) && file.getPath().endsWith(".png")
			&& file.getPath().indexOf('/', "textures/block/".length()) < 0).forEach((file, resource) -> {
				Identifier id = TEXTURE_ID_CONVERTER.fileToId(file);
				if (!skipped.matcher(id.getPath().substring("block/".length())).matches()) {
					add(id, resource, output);
				}
			});
	}

	private void add(Identifier id, Resource resource, Output output) {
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
		byte[] pixels = sort(source, entieres.contains(id.getPath()));
		PLANS.put(id, new Plan(width, height, pixels));
		double gamma = gamma(source, pixels);
		int[] hull = new int[source.length], details = new int[source.length], relief = new int[source.length];
		for (int i = 0; i < source.length; i++) {
			hull[i] = source[i] & 0xFF000000 | hull(light(source[i]), gamma) * 0x010101;
			details[i] = pixels[i] == DETAIL ? source[i] : 0;
			relief[i] = pixels[i] == DETAIL || pixels[i] == CREUX ? source[i] : 0;
		}
		output.add(sprite("coque", id), new Image(sprite("coque", id), width, height, hull));
		output.add(sprite("details", id), new Image(sprite("details", id), width, height, details));
		output.add(sprite("relief", id), new Image(sprite("relief", id), width, height, relief));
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

	private static byte[] sort(int[] source, boolean whole) {
		byte[] pixels = new byte[source.length];
		int[] lights = new int[source.length];
		int count = 0;
		for (int i = 0; i < source.length; i++) {
			pixels[i] = source[i] >>> 24 < 26 ? VIDE : !whole && colored(source[i]) ? DETAIL : COQUE;
			if (pixels[i] == COQUE) {
				lights[count++] = light(source[i]);
			}
		}
		Arrays.sort(lights, 0, count);
		int hollow = count == 0 ? 0 : lights[count / 2] * 55 / 100;
		for (int i = 0; i < source.length; i++) {
			if (pixels[i] == COQUE && light(source[i]) < hollow) {
				pixels[i] = CREUX;
			}
		}
		return pixels;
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
	 * Éclaircissement de la coque : au moins 0,6, et ce qu'il faut de plus (jusqu'à 0,22) pour amener le gris courant d'une texture sombre à
	 * {@link #TARGET}. Sans lui, une couleur vive tournerait au brun sur le dôme noir du grand réacteur. Les creux restent des creux.
	 */
	private static double gamma(int[] source, byte[] pixels) {
		int[] lights = IntStream.range(0, source.length).filter(i -> pixels[i] == COQUE).map(i -> light(source[i])).sorted().toArray();
		double median = lights.length == 0 ? 1.0 : Math.clamp(lights[lights.length / 2] / 255.0, 0.01, 0.99);
		return Math.clamp(Math.log(TARGET) / Math.log(median), 0.22, 0.6);
	}

	private static int hull(int light, double gamma) {
		return Math.min(255, Math.round((float) Math.pow(light / 255.0, gamma) * 255.0F));
	}

	@Override
	public MapCodec<Coques> codec() {
		return CODEC;
	}
}
