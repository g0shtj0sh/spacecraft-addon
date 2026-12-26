// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Les textes de l'addon. Un joueur qui ne l'a pas installé reçoit le français avec le message, au lieu d'une clé illisible. */
public final class Texts {
	private static final Map<String, String> FRENCH = read();

	private Texts() {
	}

	public static MutableComponent of(String key, Object... args) {
		String full = SpaceCraftTransfert.MOD_ID + "." + key;
		return Component.translatableWithFallback(full, FRENCH.getOrDefault(full, full), args);
	}

	private static Map<String, String> read() {
		Map<String, String> texts = new HashMap<>();
		try (InputStream in = Texts.class.getResourceAsStream("/assets/" + SpaceCraftTransfert.MOD_ID + "/lang/fr_fr.json")) {
			if (in == null) {
				throw new IOException("fr_fr.json absent du jar");
			}
			JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			json.entrySet().forEach(e -> texts.put(e.getKey(), e.getValue().getAsString()));
		} catch (IOException | RuntimeException e) {
			SpaceCraftTransfert.LOGGER.warn("Textes français illisibles", e);
		}
		return texts;
	}
}
