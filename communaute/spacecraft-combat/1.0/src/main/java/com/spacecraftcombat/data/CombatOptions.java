package com.spacecraftcombat.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Second fichier, généré : options serveur et poids des profils du distributeur. Unités dans docs/configuration.md. */
public record CombatOptions(boolean rebalanceNativeWeapons, boolean strictTurrets, boolean multiplayerWeapons, double playerDamageScale, int maxShots, int maxInterceptors, boolean damageCurve, boolean diagnostics, Set<String> empExcluded, List<double[]> profiles) {
	/** Profils dans l'ordre des identifiants réseau. */
	public static final List<String> PROFILES = List.of("balanced", "offensive", "defensive", "pursuit", "flee");
	/** Catégories dans l'ordre des poids. */
	public static final List<String> CATEGORIES = List.of("weapons", "defense", "propulsion", "special", "life");

	public static JsonObject defaults() {
		JsonObject json = new JsonObject();
		json.addProperty("version", 1);
		json.addProperty("rebalanceNativeWeapons", true);
		json.addProperty("strictTurrets", true);
		json.addProperty("multiplayerWeapons", true);
		json.addProperty("playerDamageScale", 0.1);
		json.addProperty("maxShotsPerLevel", 4096);
		json.addProperty("maxInterceptorsPerLevel", 256);
		json.addProperty("damageCurve", true);
		json.addProperty("diagnostics", false);
		json.add("empExcludedBlocks", new JsonArray());
		JsonObject profiles = new JsonObject();
		double[][] weights = {{30, 25, 30, 10, 5}, {60, 15, 15, 5, 5}, {15, 50, 25, 5, 5}, {25, 10, 55, 5, 5}, {0, 35, 55, 5, 5}};
		for (int i = 0; i < weights.length; i++) {
			JsonObject profile = new JsonObject();
			for (int j = 0; j < CATEGORIES.size(); j++) {
				profile.addProperty(CATEGORIES.get(j), weights[i][j]);
			}
			profiles.add(PROFILES.get(i), profile);
		}
		json.add("profilesPercent", profiles);
		return json;
	}

	public static CombatOptions parse(JsonObject json, String file) {
		JsonPath root = new JsonPath(file, "", Catalog.merge(defaults(), json));
		if (root.integer("version", 1, Integer.MAX_VALUE) != 1) {
			throw root.error("version", "version 1 attendue ; fichier laissé intact");
		}
		JsonPath profiles = root.child("profilesPercent");
		List<double[]> weights = new ArrayList<>();
		for (String name : PROFILES) {
			JsonPath profile = profiles.child(name);
			double[] row = new double[CATEGORIES.size()];
			double sum = 0;
			for (int i = 0; i < row.length; i++) {
				row[i] = profile.number(CATEGORIES.get(i), 0, 1000);
				sum += row[i];
			}
			if (sum <= 0) {
				throw profiles.error(name, "au moins un poids positif attendu");
			}
			weights.add(row);
		}
		if (weights.get(PROFILES.indexOf("flee"))[0] != 0) {
			throw profiles.error("flee.weapons", "la fuite coupe toujours les armes : 0 attendu");
		}
		Set<String> excluded = new LinkedHashSet<>();
		JsonElement list = json.get("empExcludedBlocks");
		if (list != null) {
			if (!list.isJsonArray()) {
				throw root.error("empExcludedBlocks", "liste d'identifiants de blocs attendue");
			}
			for (JsonElement element : list.getAsJsonArray()) {
				if (!element.isJsonPrimitive() || !element.getAsString().contains(":")) {
					throw root.error("empExcludedBlocks", "identifiant « mod:bloc » attendu : " + element);
				}
				excluded.add(element.getAsString());
			}
		}
		return new CombatOptions(root.bool("rebalanceNativeWeapons"), root.bool("strictTurrets"), root.bool("multiplayerWeapons"), root.number("playerDamageScale", 0, 100),
			root.integer("maxShotsPerLevel", 16, 100_000), root.integer("maxInterceptorsPerLevel", 1, 10_000), root.bool("damageCurve"),
			root.bool("diagnostics"), Set.copyOf(excluded), List.copyOf(weights));
	}
}
