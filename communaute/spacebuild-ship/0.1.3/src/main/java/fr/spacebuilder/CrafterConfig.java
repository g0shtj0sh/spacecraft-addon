package fr.spacebuilder;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** config/spacebuilder.json : l'équilibrage, réglable sans recompiler. */
public final class CrafterConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static CrafterConfig current = new CrafterConfig();

	/** Temps du Crafteur par rapport à la soudeuse à main : 1,5 = une fois et demie plus long. */
	public double timeMultiplier = 1.5;
	/** Électricité utilisée pendant la construction, en MW (l'assembleur de SpaceCraft : 0,08). */
	public double powerMW = 0.15;

	public static double timeMultiplier() {
		return Math.clamp(current.timeMultiplier, 0.01, 100.0);
	}

	public static double powerMW() {
		return Math.max(0.0, current.powerMW);
	}

	public static void setTimeMultiplier(double value) {
		current.timeMultiplier = value;
	}

	static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("spacebuilder.json");
		try {
			if (Files.exists(file)) {
				CrafterConfig read = GSON.fromJson(Files.readString(file), CrafterConfig.class);
				if (read != null) {
					current = read;
				}
			} else {
				Files.writeString(file, GSON.toJson(current));
			}
		} catch (IOException | JsonParseException failure) {
			SpaceBuilder.LOGGER.warn("Réglages illisibles, valeurs par défaut utilisées : {}", file, failure);
		}
	}
}
