package fr.spaceshield;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Réglages du serveur : config/spaceshield.properties. */
public final class ShieldConfig {
	/** Réserve d'un bouclier, en points de dégâts : une part fixe, puis une part par bloc du vaisseau. */
	public static double shieldPoints = 4000.0, shieldPointsPerBlock = 10.0;
	/** Énergie pour le garder levé, en kW : une part fixe, puis une part par bloc. */
	public static double shieldIdleKw = 20.0, shieldIdleKwPerBlock = 0.4;
	/** Énergie pendant qu'il se charge, en kW : une part fixe, puis une part par bloc. */
	public static double shieldChargeKw = 300.0, shieldChargeKwPerBlock = 1.0;
	/** Secondes pour le remplir à partir de rien. */
	public static double shieldChargeSeconds = 60.0;

	private ShieldConfig() {
	}

	static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("spaceshield.properties");
		Properties values = new Properties();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				values.load(reader);
			} catch (IOException | IllegalArgumentException e) {
				SpaceShield.LOGGER.warn("Réglages illisibles, valeurs par défaut", e);
				return;
			}
		}
		shieldPoints = number(values, "bouclier.points", shieldPoints, 1.0, 10_000_000.0);
		shieldPointsPerBlock = number(values, "bouclier.pointsParBloc", shieldPointsPerBlock, 0.0, 100_000.0);
		shieldIdleKw = number(values, "bouclier.kw", shieldIdleKw, 0.0, 1_000_000.0);
		shieldIdleKwPerBlock = number(values, "bouclier.kwParBloc", shieldIdleKwPerBlock, 0.0, 100_000.0);
		shieldChargeKw = number(values, "bouclier.chargeKw", shieldChargeKw, 0.0, 1_000_000.0);
		shieldChargeKwPerBlock = number(values, "bouclier.chargeKwParBloc", shieldChargeKwPerBlock, 0.0, 100_000.0);
		shieldChargeSeconds = number(values, "bouclier.chargeSecondes", shieldChargeSeconds, 1.0, 3600.0);
		if (!Files.exists(file)) {
			try (Writer writer = Files.newBufferedWriter(file)) {
				values.store(writer, "SpaceShield");
			} catch (IOException e) {
				SpaceShield.LOGGER.warn("Réglages non enregistrés", e);
			}
		}
	}

	private static double number(Properties values, String key, double fallback, double min, double max) {
		double value = fallback;
		try {
			value = Math.clamp(Double.parseDouble(values.getProperty(key, "" + fallback).trim()), min, max);
		} catch (NumberFormatException e) {
			SpaceShield.LOGGER.warn("Réglage {} illisible, {} utilisé", key, fallback);
		}
		values.putIfAbsent(key, "" + fallback);
		return value;
	}
}
