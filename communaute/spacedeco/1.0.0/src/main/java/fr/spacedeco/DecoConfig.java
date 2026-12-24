package fr.spacedeco;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Réglages du serveur : config/spacedeco.properties. */
public final class DecoConfig {
	/** Énergie d'un bloc de voile, en kW. */
	public static double fieldKwPerBlock = 1.0;
	/** Plus grand côté d'un champ, en blocs. */
	public static int fieldMaxSide = 48;
	/** Secondes pendant lesquelles le champ tient encore sans électricité. */
	public static double fieldReserveSeconds = 3.0;

	private DecoConfig() {
	}

	static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("spacedeco.properties");
		Properties values = new Properties();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				values.load(reader);
			} catch (IOException | IllegalArgumentException e) {
				SpaceDeco.LOGGER.warn("Réglages illisibles, valeurs par défaut", e);
				return;
			}
		}
		fieldKwPerBlock = number(values, "champ.kwParBloc", fieldKwPerBlock, 0.0, 1000.0);
		fieldMaxSide = (int) number(values, "champ.coteMax", fieldMaxSide, 1, 64);
		fieldReserveSeconds = number(values, "champ.reserveSecondes", fieldReserveSeconds, 0.0, 60.0);
		if (!Files.exists(file)) {
			try (Writer writer = Files.newBufferedWriter(file)) {
				values.store(writer, "SpaceDeco");
			} catch (IOException e) {
				SpaceDeco.LOGGER.warn("Réglages non enregistrés", e);
			}
		}
	}

	private static double number(Properties values, String key, double fallback, double min, double max) {
		double value = fallback;
		try {
			value = Math.clamp(Double.parseDouble(values.getProperty(key, "" + fallback).trim()), min, max);
		} catch (NumberFormatException e) {
			SpaceDeco.LOGGER.warn("Réglage {} illisible, {} utilisé", key, fallback);
		}
		values.putIfAbsent(key, "" + fallback);
		return value;
	}
}
