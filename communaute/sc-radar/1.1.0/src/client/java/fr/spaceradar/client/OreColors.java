package fr.spaceradar.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

/** Une couleur par minerai. Celles de Minecraft et de SpaceCraft sont choisies pour ne pas se confondre ; un minerai moddé prend celle de sa texture. */
final class OreColors {
	private static final Map<String, Integer> CHOSEN = Map.ofEntries(
		Map.entry("minecraft:iron_ore", 0xE8B08A), Map.entry("minecraft:copper_ore", 0xF0703A), Map.entry("minecraft:gold_ore", 0xFFD83A),
		Map.entry("minecraft:nether_gold_ore", 0xFFD83A), Map.entry("minecraft:coal_ore", 0x858C9C), Map.entry("minecraft:redstone_ore", 0xFF3434),
		Map.entry("minecraft:lapis_ore", 0x5560F0), Map.entry("minecraft:diamond_ore", 0x4FF0F0), Map.entry("minecraft:emerald_ore", 0x22D860),
		Map.entry("minecraft:nether_quartz_ore", 0xF5EDE4), Map.entry("minecraft:ancient_debris", 0xA8644A),
		Map.entry("spacecraft:nickel_ore", 0xC8D070), Map.entry("spacecraft:silicon_ore", 0xB088FF), Map.entry("spacecraft:cobalt_ore", 0x3D90FF),
		Map.entry("spacecraft:magnesium_ore", 0xFF98D4), Map.entry("spacecraft:silver_ore", 0xE6F0FA), Map.entry("spacecraft:platinum_ore", 0x6FD8C0),
		Map.entry("spacecraft:uranium_ore", 0x90FF38));
	private static final Map<Integer, Integer> KNOWN = new HashMap<>();

	private OreColors() {
	}

	static int of(int block) {
		return KNOWN.computeIfAbsent(block, any -> {
			Identifier id = BuiltInRegistries.BLOCK.getKey(BuiltInRegistries.BLOCK.byId(block));
			Integer chosen = CHOSEN.get(id.toString());
			return 0xFF000000 | (chosen != null ? chosen : fromTexture(id));
		});
	}

	/** Les textures qui portent son nom, puis celle que le jeu montre quand on casse le bloc, et sinon une couleur tirée de son nom. */
	static int fromTexture(Identifier id) {
		ResourceManager resources = Minecraft.getInstance().getResourceManager();
		List<Resource> tries = new ArrayList<>();
		resources.listResources("textures/block", file -> file.getNamespace().equals(id.getNamespace())
				&& file.getPath().substring(file.getPath().lastIndexOf('/') + 1).startsWith(id.getPath()) && file.getPath().endsWith(".png"))
			.entrySet().stream().sorted(Comparator.comparingInt(entry -> entry.getKey().getPath().length())).forEach(entry -> tries.add(entry.getValue()));
		BuiltInRegistries.BLOCK.getOptional(id).map(block -> Minecraft.getInstance().getModelManager().getBlockStateModelSet()
				.getParticleMaterial(block.defaultBlockState()).sprite().contents().name())
			.flatMap(name -> resources.getResource(name.withPath("textures/" + name.getPath() + ".png"))).ifPresent(tries::add);
		for (Resource one : tries) {
			int color = average(one);
			if (color >= 0) {
				return color;
			}
		}
		return Mth.hsvToRgb((id.toString().hashCode() * 0x9E3779B9 >>> 8 & 0xFFFF) / 65536F, 0.55F, 0.95F) & 0xFFFFFF;
	}

	/** La moyenne des pixels les plus colorés : la pierre autour est grise, elle ne compte pas. -1 si tout est gris. */
	private static int average(Resource texture) {
		try (InputStream in = texture.open(); NativeImage image = NativeImage.read(in)) {
			double red = 0, green = 0, blue = 0, total = 0;
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					int pixel = image.getPixel(x, y), r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
					int most = Math.max(r, Math.max(g, b)), least = Math.min(r, Math.min(g, b));
					if (pixel >>> 24 < 128 || most - least < 40) {
						continue;
					}
					double weight = (double) (most - least) * (most - least);
					red += r * weight;
					green += g * weight;
					blue += b * weight;
					total += weight;
				}
			}
			if (total == 0) {
				return -1;
			}
			double bright = 235 / Math.max(red, Math.max(green, blue)); // bien visible sur le fond sombre
			return part(red * bright) << 16 | part(green * bright) << 8 | part(blue * bright);
		} catch (java.io.IOException unreadable) {
			return -1;
		}
	}

	private static int part(double value) {
		return Mth.clamp((int) Math.round(value), 0, 255);
	}
}
