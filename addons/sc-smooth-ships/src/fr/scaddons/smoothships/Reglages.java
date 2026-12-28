package fr.scaddons.smoothships;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Le réglage du mod, gardé dans config/sc_smooth_ships.properties. */
public final class Reglages {
	public static volatile boolean actif = true;
	/** Passer aussi par les packs de shaders que nous n'avons pas comparés au rendu d'origine. */
	public static volatile boolean tousPacks;

	private static final Path FICHIER = FabricLoader.getInstance().getConfigDir().resolve(SmoothShips.ID + ".properties");

	private Reglages() {}

	static void lire() {
		if (!Files.exists(FICHIER)) return;
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(FICHIER)) {
			p.load(r);
			actif = Boolean.parseBoolean(p.getProperty("enabled", "true"));
			tousPacks = Boolean.parseBoolean(p.getProperty("any_shader_pack", "false"));
		} catch (IOException | IllegalArgumentException e) {
			SmoothShips.LOG.warn("Settings not readable, defaults used: {}", e.toString());
		}
	}

	public static void ecrire() {
		Properties p = new Properties();
		p.setProperty("enabled", "" + actif);
		p.setProperty("any_shader_pack", "" + tousPacks);
		try (Writer w = Files.newBufferedWriter(FICHIER)) {
			p.store(w, null);
		} catch (IOException e) {
			SmoothShips.LOG.warn("Settings not saved: {}", e.toString());
		}
	}
}
