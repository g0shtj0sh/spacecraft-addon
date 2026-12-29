package com.spacecraftcombat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Passage d'une surcharge des schémas 2 à 5 au schéma 6, sur une copie et sans perdre les choix de l'administrateur. */
public final class Migration {
	private static final String ARCHIVE = "archivedStealth";

	private Migration() {
	}

	/** Version lue, 6 quand la clé est absente d'une surcharge partielle. */
	public static int version(JsonObject json, String file) {
		return json.has("schemaVersion") ? new JsonPath(file, "", json).integer("schemaVersion", 0, Integer.MAX_VALUE) : Catalog.SCHEMA;
	}

	/** Copie au schéma 6. Une surcharge déjà à jour ressort égale ; un schéma plus récent ou trop ancien est refusé. */
	public static JsonObject migrate(JsonObject json, String file) {
		int version = version(json, file);
		if (version > Catalog.SCHEMA) {
			throw new CatalogException(file + " : schemaVersion : schéma " + version + " plus récent que le schéma " + Catalog.SCHEMA
				+ " attendu ; fichier laissé intact");
		}
		if (version < 2) {
			throw new CatalogException(file + " : schemaVersion : schéma " + version + " non pris en charge (2 à " + Catalog.SCHEMA + ")");
		}
		JsonObject copy = json.deepCopy();
		if (version == Catalog.SCHEMA) {
			return copy;
		}
		JsonObject archive = copy.has(ARCHIVE) && copy.get(ARCHIVE).isJsonObject() ? copy.getAsJsonObject(ARCHIVE) : new JsonObject();
		archive(copy, "", archive);
		if (!archive.isEmpty()) {
			copy.add(ARCHIVE, archive);
		}
		for (String key : List.of("defaultProfile", "profile")) {
			if (copy.has(key) && copy.get(key).isJsonPrimitive() && stealth(copy.get(key).getAsString())) {
				copy.addProperty(key, "balanced");
			}
		}
		copy.addProperty("schemaVersion", Catalog.SCHEMA);
		return copy;
	}

	private static boolean stealth(String key) {
		String name = key.toLowerCase(Locale.ROOT);
		return name.contains("cloak") || name.contains("stealth") || name.contains("furtif") || name.contains("furtiv")
			|| name.equals("reveal") || name.startsWith("reveal") || name.contains("camouflage");
	}

	private static void archive(JsonObject object, String path, JsonObject archive) {
		for (String key : new ArrayList<>(object.keySet())) {
			if (key.equals(ARCHIVE)) {
				continue;
			}
			JsonElement value = object.get(key);
			String full = path.isEmpty() ? key : path + "." + key;
			if (stealth(key)) {
				archive.add(full, value);
				object.remove(key);
			} else if (value.isJsonObject()) {
				archive(value.getAsJsonObject(), full, archive);
			}
		}
	}
}
