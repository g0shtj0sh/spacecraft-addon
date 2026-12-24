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

	/** Secondes d'invisibilité avec une réserve pleine, puis secondes pour la refaire. */
	public static double cloakSeconds = 20.0, cloakRechargeSeconds = 90.0;
	/** Énergie pendant qu'il cache le vaisseau, en kW : une part fixe, puis une part par bloc. */
	public static double cloakKw = 400.0, cloakKwPerBlock = 1.5;
	/** Énergie pendant qu'il se recharge, en kW : une part fixe, puis une part par bloc. */
	public static double cloakRechargeKw = 150.0, cloakRechargeKwPerBlock = 0.5;
	/** Secondes pendant lesquelles un coup montre le vaisseau. */
	public static double cloakSeenSeconds = 2.0;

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
		int before = values.size();
		shieldPoints = number(values, "bouclier.points", shieldPoints, 1.0, 10_000_000.0);
		shieldPointsPerBlock = number(values, "bouclier.pointsParBloc", shieldPointsPerBlock, 0.0, 100_000.0);
		shieldIdleKw = number(values, "bouclier.kw", shieldIdleKw, 0.0, 1_000_000.0);
		shieldIdleKwPerBlock = number(values, "bouclier.kwParBloc", shieldIdleKwPerBlock, 0.0, 100_000.0);
		shieldChargeKw = number(values, "bouclier.chargeKw", shieldChargeKw, 0.0, 1_000_000.0);
		shieldChargeKwPerBlock = number(values, "bouclier.chargeKwParBloc", shieldChargeKwPerBlock, 0.0, 100_000.0);
		shieldChargeSeconds = number(values, "bouclier.chargeSecondes", shieldChargeSeconds, 1.0, 3600.0);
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
