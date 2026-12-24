package fr.spaceguide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** La recette d'un objet, lue dans les fichiers de SpaceCraft : si le mod la change, le guide suit. */
record Recipes(String where, double seconds, Map<Item, Integer> parts) {
	static final Recipes NONE = new Recipes("", 0.0, Map.of());

	static Recipes of(Item item) {
		var id = BuiltInRegistries.ITEM.getKey(item);
		if (!id.getNamespace().equals("spacecraft")) {
			return NONE;
		}
		String name = id.getPath();
		for (String file : new String[] {"assembling/" + name, name}) {
			Path path = FabricLoader.getInstance().getModContainer("spacecraft").flatMap(mod -> mod.findPath("data/spacecraft/recipe/" + file + ".json")).orElse(null);
			if (path == null) {
				continue;
			}
			try {
				JsonObject json = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
				if (json.getAsJsonObject("result").get("id").getAsString().equals(id.toString())) {
					return read(json, file);
				}
			} catch (IOException | RuntimeException changed) {
				// Format inconnu (nouvelle version du mod) : la fiche se passe de recette.
				return NONE;
			}
		}
		return NONE;
	}

	private static Recipes read(JsonObject json, String file) {
		Map<Item, Integer> parts = new LinkedHashMap<>();
		double seconds = json.has("time") ? json.get("time").getAsInt() / 20.0 : 0.0;
		if (json.has("pattern")) {
			for (JsonElement row : json.getAsJsonArray("pattern")) {
				for (char c : row.getAsString().toCharArray()) {
					if (c != ' ') {
						add(parts, json.getAsJsonObject("key").get(String.valueOf(c)), 1);
					}
				}
			}
		} else {
			for (JsonElement entry : json.getAsJsonArray("ingredients")) {
				if (entry instanceof JsonObject counted) {
					add(parts, counted.get("ingredient"), counted.has("count") ? counted.get("count").getAsInt() : 1);
				} else {
					add(parts, entry, 1);
				}
			}
		}
		return new Recipes(file.startsWith("assembling/") ? "assembler" : "table", seconds, parts);
	}

	private static void add(Map<Item, Integer> parts, JsonElement ingredient, int count) {
		String id = ingredient instanceof JsonArray several ? several.get(0).getAsString() : ingredient.getAsString();
		Item item = BuiltInRegistries.ITEM.getOptional(Guide.id(id)).orElse(Items.AIR);
		if (item != Items.AIR) {
			parts.merge(item, count, Integer::sum);
		}
	}
}
