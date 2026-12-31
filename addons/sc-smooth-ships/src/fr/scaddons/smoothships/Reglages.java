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
	public static volatile boolean tousPacks = true;
	/** Dessiner nous-mêmes le terrain lointain de Distant Horizons. */
	public static volatile boolean lointain = true;
	private static final String LOINTAIN = "distant_horizons";
	/** Clé neuve : la 0.2.0 écrivait any_shader_pack=false d'office, sans que le joueur l'ait choisi. */
	private static final String TOUS_PACKS = "all_shader_packs";

	private static final Path FICHIER = FabricLoader.getInstance().getConfigDir().resolve(SmoothShips.ID + ".properties");

	private Reglages() {}

	static void lire() {
		if (!Files.exists(FICHIER)) return;
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(FICHIER)) {
			p.load(r);
			actif = Boolean.parseBoolean(p.getProperty("enabled", "true"));
			lointain = Boolean.parseBoolean(p.getProperty(LOINTAIN, "true"));
			tousPacks = Boolean.parseBoolean(p.getProperty(TOUS_PACKS, "true"));
		} catch (IOException | IllegalArgumentException e) {
			SmoothShips.LOG.warn("Settings not readable, defaults used: {}", e.toString());
		}
	}

	public static void ecrire() {
		Properties p = new Properties();
		p.setProperty("enabled", "" + actif);
		p.setProperty(LOINTAIN, "" + lointain);
		p.setProperty(TOUS_PACKS, "" + tousPacks);
		try (Writer w = Files.newBufferedWriter(FICHIER)) {
			p.store(w, null);
		} catch (IOException e) {
			SmoothShips.LOG.warn("Settings not saved: {}", e.toString());
		}
	}
}
