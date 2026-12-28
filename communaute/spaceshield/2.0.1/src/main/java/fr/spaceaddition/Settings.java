package fr.spaceaddition;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Réglages du serveur : config/spaceshield.properties. Le fichier garde le nom d'avant, pour ne pas perdre les réglages déjà faits. */
public final class Settings {
	/** Secondes d'invisibilité avec une réserve pleine, puis secondes pour la refaire. */
	public static double cloakSeconds = 20.0, cloakRechargeSeconds = 90.0;
	/** Énergie pendant qu'il cache le vaisseau, en kW : une part fixe, puis une part par bloc. */
	public static double cloakKw = 400.0, cloakKwPerBlock = 1.5;
	/** Énergie pendant qu'il se recharge, en kW : une part fixe, puis une part par bloc. */
	public static double cloakRechargeKw = 150.0, cloakRechargeKwPerBlock = 0.5;
	/** Secondes pendant lesquelles un coup montre le vaisseau. */
	public static double cloakSeenSeconds = 2.0;

	private Settings() {
	}

	static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("spaceshield.properties");
		Properties values = new Properties();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				values.load(reader);
			} catch (IOException | IllegalArgumentException e) {
				SpaceAddition.LOGGER.warn("Réglages illisibles, valeurs par défaut", e);
				return;
			}
		}
		int before = values.size();
		cloakSeconds = number(values, "camouflage.secondes", cloakSeconds, 1.0, 3600.0);
		cloakRechargeSeconds = number(values, "camouflage.rechargeSecondes", cloakRechargeSeconds, 1.0, 36000.0);
		cloakKw = number(values, "camouflage.kw", cloakKw, 0.0, 1_000_000.0);
		cloakKwPerBlock = number(values, "camouflage.kwParBloc", cloakKwPerBlock, 0.0, 100_000.0);
		cloakRechargeKw = number(values, "camouflage.rechargeKw", cloakRechargeKw, 0.0, 1_000_000.0);
		cloakRechargeKwPerBlock = number(values, "camouflage.rechargeKwParBloc", cloakRechargeKwPerBlock, 0.0, 100_000.0);
		cloakSeenSeconds = number(values, "camouflage.visibleSecondes", cloakSeenSeconds, 0.0, 600.0);
		// Un réglage qui manque, comme après une mise à jour, est ajouté au fichier.
		if (values.size() != before) {
			try (Writer writer = Files.newBufferedWriter(file)) {
				values.store(writer, "Space and addition");
			} catch (IOException e) {
				SpaceAddition.LOGGER.warn("Réglages non enregistrés", e);
			}
		}
	}

	private static double number(Properties values, String key, double fallback, double min, double max) {
		double value = fallback;
		try {
			value = Math.clamp(Double.parseDouble(values.getProperty(key, "" + fallback).trim()), min, max);
		} catch (NumberFormatException e) {
			SpaceAddition.LOGGER.warn("Réglage {} illisible, {} utilisé", key, fallback);
		}
		values.putIfAbsent(key, "" + fallback);
		return value;
	}
}
