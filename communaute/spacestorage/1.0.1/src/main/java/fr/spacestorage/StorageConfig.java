package fr.spacestorage;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Réglages du serveur : config/spacestorage.properties. */
public final class StorageConfig {
	/** Énergie du stockage central, en kW. 0 : aucune. */
	public static double storageKw = 5.0;

	private StorageConfig() {
	}

	static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("spacestorage.properties");
		Properties values = new Properties();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				values.load(reader);
			} catch (IOException | IllegalArgumentException e) {
				SpaceStorage.LOGGER.warn("Réglages illisibles, valeurs par défaut", e);
				return;
			}
		}
		storageKw = number(values, "stockage.kw", storageKw, 0.0, 1000.0);
		if (!Files.exists(file)) {
			try (Writer writer = Files.newBufferedWriter(file)) {
				values.store(writer, "SpaceStorage");
			} catch (IOException e) {
				SpaceStorage.LOGGER.warn("Réglages non enregistrés", e);
			}
		}
	}

	private static double number(Properties values, String key, double fallback, double min, double max) {
		double value = fallback;
		try {
			value = Math.clamp(Double.parseDouble(values.getProperty(key, "" + fallback).trim()), min, max);
		} catch (NumberFormatException e) {
			SpaceStorage.LOGGER.warn("Réglage {} illisible, {} utilisé", key, fallback);
		}
		values.putIfAbsent(key, "" + fallback);
		return value;
	}
}
