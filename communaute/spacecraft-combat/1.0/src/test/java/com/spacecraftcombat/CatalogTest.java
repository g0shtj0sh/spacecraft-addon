package com.spacecraftcombat;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spacecraftcombat.data.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

class CatalogTest {
	private static final Catalog C = Catalog.parse(Catalog.defaults(), "test");

	@Test
	void t01_catalogue() {
		assertEquals(20, C.weapons().size());
		assertEquals(9, C.types().size());
		assertEquals(new HashSet<>(Catalog.WEAPON_IDS), C.weapons().keySet());
		assertEquals(4800, C.weapon("railgun").spec().energyPerShotKj());
		assertEquals(2.5, C.weapon("gatling").spec().energyPerShotKj(), 1e-9);
	}

	@Test
	void t12_montageDeControle() {
		assertArrayEquals(new double[] {1318.33, 1651.67}, dps(200), 0.01);
		assertArrayEquals(new double[] {913.33, 706.67}, dps(300), 0.01);
	}

	private static double[] dps(double range) {
		double shield = 0;
		double hull = 0;
		for (Map.Entry<String, Integer> e : Map.of("gatling", 6, "ion_cannon", 4, "medium_plasma", 4, "standard_missile", 2).entrySet()) {
			WeaponDef def = C.weapon(e.getKey());
			if (def.range() >= range) {
				shield += def.sustainedDps() * def.shieldMultiplier() * e.getValue();
				hull += def.sustainedDps() * def.hullMultiplier() * e.getValue();
			}
		}
		return new double[] {shield, hull};
	}

	@Test
	void t36_essaiCanonLourd() {
		JsonObject on = JsonParser.parseString("{\"experiments\":{\"heavyCannonShield\":{\"enabled\":true}}}").getAsJsonObject();
		Catalog b = Catalog.parse(Catalog.merge(Catalog.defaults(), on), "b");
		assertEquals(75, C.weapon("heavy_cannon").shieldMultiplier() * 100, 1e-9);
		assertEquals(55, b.weapon("heavy_cannon").shieldMultiplier() * 100, 1e-9);
		assertEquals(1, b.weapon("heavy_cannon").hullMultiplier());
		assertEquals(0.75, b.weapon("gatling").shieldMultiplier());
	}

	@Test
	void erreursNommentLaCle() {
		JsonObject json = Catalog.defaults();
		json.getAsJsonArray("weapons").get(3).getAsJsonObject().addProperty("shotsPerSecond", -1);
		CatalogException e = assertThrows(CatalogException.class, () -> Catalog.parse(json, "armement.json"));
		assertTrue(e.getMessage().contains("armement.json") && e.getMessage().contains("weapons[medium_plasma].shotsPerSecond"), e.getMessage());
		JsonObject guided = Catalog.defaults();
		guided.addProperty("guided", true);
		assertThrows(CatalogException.class, () -> Catalog.parse(guided, "x"));
	}

	@Test
	void t54_migration(@TempDir Path folder) throws Exception {
		Path file = folder.resolve(CombatConfig.WEAPONS_FILE);
		Files.writeString(file, "{\"schemaVersion\":5,\"features\":{\"cloaking\":true},\"mechanics\":{\"emergencyReserve\":{\"defaultPercent\":25}},"
			+ "\"weapons\":[{\"id\":\"gatling\",\"energyPerShotKj\":4}]}");
		Catalog before = CombatConfig.catalog();
		CombatOptions options = CombatConfig.options();
		try {
			List<String> errors = new ArrayList<>();
			assertTrue(CombatConfig.load(folder, errors::add), errors::toString);
			String first = Files.readString(file);
			assertEquals(25, CombatConfig.catalog().reserve().defaultPercent());
			assertEquals(4, CombatConfig.catalog().weapon("gatling").spec().energyPerShotKj());
			assertTrue(Files.exists(folder.resolve("armement.json.schema5.bak")));
			assertTrue(CombatConfig.load(folder, errors::add));
			assertEquals(first, Files.readString(file));
			// Schéma plus récent : fichier intact, dernier état valide conservé.
			Files.writeString(file, "{\"schemaVersion\":9}");
			assertFalse(CombatConfig.load(folder, errors::add));
			assertEquals("{\"schemaVersion\":9}", Files.readString(file));
			assertEquals(4, CombatConfig.catalog().weapon("gatling").spec().energyPerShotKj());
			assertTrue(errors.getFirst().contains("schemaVersion"));
		} finally {
			CombatConfig.use(before);
			CombatConfig.use(options);
		}
	}

	/** L'exemple de surcharge donné dans la documentation se charge tel quel et ne change que l'arme citée. */
	@Test
	void documentedOverlayWorks(@TempDir Path folder) throws Exception {
		String text = Files.readString(Path.of("docs/configuration.md")).replace("\r", "");
		int start = text.indexOf("```json\n") + 8;
		Files.writeString(folder.resolve("armement.json"), text.substring(start, text.indexOf("```", start)));
		Catalog before = CombatConfig.catalog();
		try {
			java.util.List<String> problems = new java.util.ArrayList<>();
			assertTrue(CombatConfig.load(folder, problems::add), problems.toString());
			assertEquals(30, CombatConfig.catalog().weapon("ion_cannon").damage());
			assertEquals(before.weapon("railgun"), CombatConfig.catalog().weapon("railgun"));
		} finally {
			CombatConfig.use(before);
		}
	}
}
