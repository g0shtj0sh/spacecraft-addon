package fr.spacebounty;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Réglages du serveur, dans config/spacebounty.json. */
public final class BountyConfig {
	/** Commande lancée au nom du joueur pour lire son solde ; le premier nombre de la réponse est retenu. */
	public String balanceCommand = "money";
	/** Commandes lancées par la console. À remplir selon le système d'argent du serveur. */
	public String takeCommand = "money remove {joueur} {montant}";
	public String giveCommand = "money add {joueur} {montant}";
	public String currency = "€";
	public long minimum = 100;
	public int taxPercent = 10;
	public double expireDays = 7;
	public double restDays = 3;
	/** Au bout de ce temps, un chasseur qui n'a pas réussi laisse sa place. */
	public double huntHours = 24;
	public int zoneMax = 500;
	public int zoneMin = 150;
	public int updateSeconds = 120;
	/** Une cible plus rapide que fastSpeed (blocs par seconde) est relevée toutes les fastUpdateSeconds. */
	public int fastUpdateSeconds = 45;
	public double fastSpeed = 12;
	public int alertDistance = 150;

	/** Version de ce fichier, ne pas toucher. */
	public int version;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static BountyConfig current = new BountyConfig();

	public static BountyConfig get() {
		return current;
	}

	static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("spacebounty.json");
		try {
			if (Files.exists(file)) {
				BountyConfig read = GSON.fromJson(Files.readString(file), BountyConfig.class);
				if (read != null) {
					current = read;
					if (current.version < 3 && current.updateSeconds == 180) {
						current.updateSeconds = 120;
					}
					if (current.version < 2) {
						// Réglages d'avant l'équilibrage : on ne change que ceux restés tels quels.
						current.zoneMin = current.zoneMin == 100 ? 150 : current.zoneMin;
						current.huntHours = current.huntHours == 48 ? 24 : current.huntHours;
					}
				}
			}
			current.version = 3;
			current.minimum = Math.max(1, current.minimum);
			current.taxPercent = Math.clamp(current.taxPercent, 0, 90);
			current.zoneMin = Math.max(16, current.zoneMin);
			current.zoneMax = Math.max(current.zoneMin, current.zoneMax);
			current.updateSeconds = Math.max(5, current.updateSeconds);
			current.fastUpdateSeconds = Math.clamp(current.fastUpdateSeconds, 5, current.updateSeconds);
			current.fastSpeed = Math.max(1, current.fastSpeed);
			Files.writeString(file, GSON.toJson(current));
		} catch (IOException | RuntimeException e) {
			SpaceBounty.LOGGER.error("config/spacebounty.json illisible, réglages de base utilisés", e);
		}
	}
}
