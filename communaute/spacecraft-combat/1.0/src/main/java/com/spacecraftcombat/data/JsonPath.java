package com.spacecraftcombat.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Lecture stricte d'un objet JSON qui sait dire où se trouve une valeur fautive. */
record JsonPath(String file, String path, JsonObject object) {
	CatalogException error(String key, String problem) {
		return new CatalogException(file + " : " + (path.isEmpty() ? key : path + "." + key) + " : " + problem);
	}

	boolean has(String key) {
		return object.has(key) && !object.get(key).isJsonNull();
	}

	private JsonElement require(String key) {
		if (!has(key)) {
			throw error(key, "clé absente");
		}
		return object.get(key);
	}

	JsonPath child(String key) {
		if (!require(key).isJsonObject()) {
			throw error(key, "objet attendu");
		}
		return new JsonPath(file, path.isEmpty() ? key : path + "." + key, object.getAsJsonObject(key));
	}

	JsonArray array(String key) {
		if (!require(key).isJsonArray()) {
			throw error(key, "liste attendue");
		}
		return object.getAsJsonArray(key);
	}

	JsonPath item(String key, int index) {
		JsonElement element = array(key).get(index);
		if (!element.isJsonObject()) {
			throw error(key + "[" + index + "]", "objet attendu");
		}
		JsonObject item = element.getAsJsonObject();
		String name = item.has("id") && item.get("id").isJsonPrimitive() ? item.get("id").getAsString() : Integer.toString(index);
		return new JsonPath(file, (path.isEmpty() ? key : path + "." + key) + "[" + name + "]", item);
	}

	double number(String key, double min, double max) {
		JsonElement element = require(key);
		if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
			throw error(key, "nombre attendu");
		}
		double value = element.getAsDouble();
		if (!Double.isFinite(value) || value < min || value > max) {
			throw error(key, value + " hors des bornes " + min + " à " + max);
		}
		return value;
	}

	double positive(String key, double max) {
		double value = number(key, 0, max);
		if (value <= 0) {
			throw error(key, "valeur strictement positive attendue");
		}
		return value;
	}

	int integer(String key, int min, int max) {
		double value = number(key, min, max);
		if (value != Math.rint(value)) {
			throw error(key, "nombre entier attendu, lu " + value);
		}
		return (int) value;
	}

	boolean bool(String key) {
		JsonElement element = require(key);
		if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
			throw error(key, "true ou false attendu");
		}
		return element.getAsBoolean();
	}

	String text(String key) {
		JsonElement element = require(key);
		if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
			throw error(key, "texte attendu");
		}
		return element.getAsString();
	}

	void expect(String key, String wanted) {
		if (!wanted.equals(text(key))) {
			throw error(key, "seule la valeur « " + wanted + " » est prise en charge");
		}
	}

	void expect(String key, boolean wanted) {
		if (bool(key) != wanted) {
			throw error(key, "seule la valeur " + wanted + " est prise en charge");
		}
	}
}
