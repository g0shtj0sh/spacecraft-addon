package fr.spacecraftsuit.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.spacecraftsuit.SpaceCraftSuit;
import fr.spacecraftsuit.SuitLook;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/** Les tenues gardées par le joueur, sur son ordinateur : il les retrouve dans tous ses mondes et serveurs. */
public final class Outfits {
	public static final int SLOTS = 12;
	public static final int NAME_LENGTH = 16;

	public record Outfit(String name, SuitLook look) {
		static final Codec<Outfit> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("name").forGetter(Outfit::name),
			SuitLook.CODEC.fieldOf("look").forGetter(Outfit::look)
		).apply(i, Outfit::new));
	}

	private static final Codec<Map<String, Outfit>> FILE = Codec.unboundedMap(Codec.STRING, Outfit.CODEC);
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("spacecraft_suit_outfits.json");
	private static @Nullable Map<Integer, Outfit> outfits;

	private Outfits() {
	}

	public static @Nullable Outfit get(int slot) {
		return all().get(slot);
	}

	public static void put(int slot, Outfit outfit) {
		all().put(slot, outfit);
		save();
	}

	public static void remove(int slot) {
		all().remove(slot);
		save();
	}

	private static Map<Integer, Outfit> all() {
		if (outfits == null) {
			outfits = load();
		}
		return outfits;
	}

	private static Map<Integer, Outfit> load() {
		Map<Integer, Outfit> loaded = new TreeMap<>();
		if (!Files.exists(PATH)) {
			return loaded;
		}
		try {
			JsonElement json = JsonParser.parseString(Files.readString(PATH));
			FILE.parse(JsonOps.INSTANCE, json).getOrThrow().forEach((slot, outfit) -> loaded.put(Integer.parseInt(slot), outfit));
		} catch (IOException | RuntimeException e) {
			SpaceCraftSuit.LOGGER.error("Tenues illisibles, fichier mis de côté : {}", PATH, e);
			loaded.clear();
			try {
				Files.move(PATH, PATH.resolveSibling(PATH.getFileName() + ".illisible"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException again) {
				SpaceCraftSuit.LOGGER.error("Impossible de mettre le fichier de côté", again);
			}
		}
		return loaded;
	}

	private static void save() {
		Map<String, Outfit> named = all().entrySet().stream().collect(Collectors.toMap(e -> e.getKey().toString(), Map.Entry::getValue));
		try {
			Files.createDirectories(PATH.getParent());
			// Écrit à côté puis remplace : une coupure en plein milieu ne détruit pas les tenues.
			Path temporary = PATH.resolveSibling(PATH.getFileName() + ".tmp");
			Files.writeString(temporary, FILE.encodeStart(JsonOps.INSTANCE, named).getOrThrow().toString());
			Files.move(temporary, PATH, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException | RuntimeException e) {
			SpaceCraftSuit.LOGGER.error("Tenues non enregistrées", e);
		}
	}
}
