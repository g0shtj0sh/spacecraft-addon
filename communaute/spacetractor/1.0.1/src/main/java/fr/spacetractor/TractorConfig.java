package fr.spacetractor;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Réglages du serveur : config/spacetractor.properties. */
public final class TractorConfig {
	/** Plus longue portée réglable d'un rayon tracteur, en blocs. */
	public static int tractorMaxRange = 32;
	/** Force d'un rayon tracteur, en kN : moins de la moitié d'un petit propulseur ionique. */
	public static double tractorForceKn = 250.0;
	/** Au-delà de cette masse, en tonnes, un vaisseau est trop lourd. */
	public static double tractorMaxTons = 100.0;
	/** Énergie d'un rayon qui tire un vaisseau de toute sa force, en kW. */
	public static double tractorKw = 400.0;

	private TractorConfig() {
	}

	static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("spacetractor.properties");
		Properties values = new Properties();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				values.load(reader);
			} catch (IOException | IllegalArgumentException e) {
				SpaceTractor.LOGGER.warn("Réglages illisibles, valeurs par défaut", e);
				return;
			}
		}
		tractorMaxRange = (int) number(values, "tracteur.porteeMax", tractorMaxRange, 4, 128);
		tractorForceKn = number(values, "tracteur.forceKn", tractorForceKn, 0.0, 1_000_000.0);
		tractorMaxTons = number(values, "tracteur.masseMaxTonnes", tractorMaxTons, 0.0, 1_000_000.0);
		tractorKw = number(values, "tracteur.kw", tractorKw, 0.0, 100_000.0);
		if (!Files.exists(file)) {
			try (Writer writer = Files.newBufferedWriter(file)) {
				values.store(writer, "SpaceTractor");
			} catch (IOException e) {
				SpaceTractor.LOGGER.warn("Réglages non enregistrés", e);
			}
		}
	}

	private static double number(Properties values, String key, double fallback, double min, double max) {
		double value = fallback;
		try {
			value = Math.clamp(Double.parseDouble(values.getProperty(key, "" + fallback).trim()), min, max);
		} catch (NumberFormatException e) {
			SpaceTractor.LOGGER.warn("Réglage {} illisible, {} utilisé", key, fallback);
		}
		values.putIfAbsent(key, "" + fallback);
		return value;
	}
}
