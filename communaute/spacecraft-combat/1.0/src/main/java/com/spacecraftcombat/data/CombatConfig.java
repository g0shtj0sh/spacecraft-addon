package com.spacecraftcombat.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Consumer;

/** Réglages actifs du serveur. Une erreur garde le dernier état valide ; un schéma plus récent laisse le fichier intact. */
public final class CombatConfig {
	public static final String WEAPONS_FILE = "armement.json";
	public static final String OPTIONS_FILE = "reglages.json";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static volatile Catalog catalog = Catalog.parse(Catalog.defaults(), "armement-v1.json");
	private static volatile CombatOptions options = CombatOptions.parse(new JsonObject(), OPTIONS_FILE);

	private CombatConfig() {
	}

	public static Catalog catalog() {
		return catalog;
	}

	public static CombatOptions options() {
		return options;
	}

	/** Lit les deux fichiers du dossier, crée ceux qui manquent. Renvoie vrai si tout est valide. */
	public static boolean load(Path folder, Consumer<String> report) {
		boolean valid = true;
		try {
			catalog = loadWeapons(folder.resolve(WEAPONS_FILE));
		} catch (CatalogException | IOException exception) {
			report.accept(exception.getMessage());
			valid = false;
		}
		try {
			options = loadOptions(folder.resolve(OPTIONS_FILE));
		} catch (CatalogException | IOException exception) {
			report.accept(exception.getMessage());
			valid = false;
		}
		return valid;
	}

	static Catalog loadWeapons(Path file) throws IOException {
		if (!Files.exists(file)) {
			JsonObject empty = new JsonObject();
			empty.addProperty("schemaVersion", Catalog.SCHEMA);
			write(file, empty);
		}
		JsonObject overlay = read(file);
		JsonObject current = Migration.migrate(overlay, file.toString());
		Catalog parsed = Catalog.parse(Catalog.merge(Catalog.defaults(), current), file.toString());
		if (!current.equals(overlay)) {
			// La copie d'origine reste à côté ; la conversion n'est écrite qu'après une validation réussie.
			Files.copy(file, file.resolveSibling(file.getFileName() + ".schema" + Migration.version(overlay, file.toString()) + ".bak"),
				StandardCopyOption.REPLACE_EXISTING);
			write(file, current);
		}
		return parsed;
	}

	static CombatOptions loadOptions(Path file) throws IOException {
		if (!Files.exists(file)) {
			write(file, CombatOptions.defaults());
		}
		return CombatOptions.parse(read(file), file.toString());
	}

	private static JsonObject read(Path file) throws IOException {
		try {
			return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		} catch (JsonParseException | IllegalStateException exception) {
			throw new CatalogException(file + " : JSON illisible : " + exception.getMessage());
		}
	}

	private static void write(Path file, JsonObject json) throws IOException {
		Files.createDirectories(file.getParent());
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temporary, GSON.toJson(json) + "\n");
		Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Pour les essais : remplace le catalogue actif. */
	public static void use(Catalog replacement) {
		catalog = replacement;
	}

	public static void use(CombatOptions replacement) {
		options = replacement;
	}
}
