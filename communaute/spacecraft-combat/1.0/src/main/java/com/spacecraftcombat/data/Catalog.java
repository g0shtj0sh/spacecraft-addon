package com.spacecraftcombat.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spacecraftcombat.data.WeaponDef.DamageType;
import com.spacecraftcombat.sim.DamageCurve;
import com.spacecraftcombat.sim.EmpState;
import com.spacecraftcombat.sim.WeaponCycle;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Catalogue validé et immuable, construit depuis l'annexe B et sa surcharge serveur éventuelle. */
public record Catalog(Map<String, DamageType> types, Map<String, WeaponDef> weapons, EmpState.Rules emp, double offlineFraction,
	DamageCurve curve, Reserve reserve, Disruption disruption, Relay relay, Targeting targeting, AntiEmp antiEmp, Features features,
	int shieldPauseTicks) {
	public static final int SCHEMA = 6;
	public static final String RESOURCE = "/data/spacecraft_combat/armement-v1.json";
	/** Identifiants des 20 armes, dans l'ordre du catalogue ; les blocs et objets enregistrés en dépendent. */
	public static final List<String> WEAPON_IDS = List.of("gatling", "ion_cannon", "light_laser", "medium_plasma", "standard_missile", "railgun",
		"flak", "emp_cannon", "disruptor", "heavy_machinegun", "autocannon", "heavy_cannon", "heavy_ion", "heavy_laser", "light_plasma",
		"heavy_plasma", "light_missile", "heavy_missile", "torpedo", "artillery");
	public static final List<String> TYPE_IDS = List.of("kinetic", "ion", "energy", "plasma", "explosive", "piercing", "fragmentation", "emp",
		"disruptor");
	public static final List<String> COMPUTER_IDS = List.of("targeting_computer_basic", "targeting_computer_advanced",
		"targeting_computer_military");

	public record Reserve(List<Integer> presets, int defaultPercent, double restartMarginPercent) {
	}

	public record Disruption(int pauseTicks, int cooldownTicks) {
	}

	public record Relay(double activeKw, int stableTicks) {
	}

	/** Niveau d'un ordinateur : avances permises et estimation du bouclier. */
	public record Computer(String id, double activeKw, int leadLevel, boolean shieldEstimate) {
	}

	public record Targeting(List<Computer> computers, int intervalTicks, int shieldStepPercent) {
		public @Nullable Computer byId(String id) {
			for (Computer computer : computers) {
				if (computer.id().equals(id)) {
					return computer;
				}
			}
			return null;
		}
	}

	public record AntiEmp(double range, double coneHalfDegrees, int scanTicks, int reactionTicks, double speed, double idleKw, double rechargeKw,
		double shotKj, int minIntervalTicks, int magazine, int reloadTicks, int defaultMode, double degreesPerSecond) {
	}

	public record Features(boolean pointDefense, boolean reserve, boolean preview, boolean relay, boolean computers) {
	}

	public WeaponDef weapon(String id) {
		WeaponDef def = weapons.get(id);
		if (def == null) {
			throw new IllegalArgumentException("arme inconnue : " + id);
		}
		return def;
	}

	/** Annexe B livrée dans le jar. */
	public static JsonObject defaults() {
		try (InputStream stream = Catalog.class.getResourceAsStream(RESOURCE)) {
			if (stream == null) {
				throw new CatalogException("ressource absente : " + RESOURCE);
			}
			return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	/** Pose une surcharge sur une copie : objets fusionnés, listes d'objets à {@code id} fusionnées par identifiant, reste remplacé. */
	public static JsonObject merge(JsonObject base, JsonObject overlay) {
		JsonObject merged = base.deepCopy();
		for (Map.Entry<String, JsonElement> entry : overlay.entrySet()) {
			JsonElement old = merged.get(entry.getKey());
			JsonElement value = entry.getValue();
			if (old != null && old.isJsonObject() && value.isJsonObject()) {
				merged.add(entry.getKey(), merge(old.getAsJsonObject(), value.getAsJsonObject()));
			} else if (old != null && old.isJsonArray() && value.isJsonArray() && identified(old.getAsJsonArray())
				&& identified(value.getAsJsonArray())) {
				merged.add(entry.getKey(), mergeById(old.getAsJsonArray(), value.getAsJsonArray()));
			} else {
				merged.add(entry.getKey(), value.deepCopy());
			}
		}
		return merged;
	}

	private static boolean identified(JsonArray array) {
		for (JsonElement element : array) {
			if (!element.isJsonObject() || !element.getAsJsonObject().has("id")) {
				return false;
			}
		}
		return !array.isEmpty();
	}

	private static JsonArray mergeById(JsonArray base, JsonArray overlay) {
		JsonArray merged = base.deepCopy();
		for (JsonElement element : overlay) {
			JsonObject item = element.getAsJsonObject();
			int found = -1;
			for (int i = 0; i < merged.size(); i++) {
				if (merged.get(i).getAsJsonObject().get("id").equals(item.get("id"))) {
					found = i;
				}
			}
			if (found < 0) {
				merged.add(item.deepCopy());
			} else {
				merged.set(found, merge(merged.get(found).getAsJsonObject(), item));
			}
		}
		return merged;
	}

	public static Catalog parse(JsonObject json, String file) {
		JsonPath root = new JsonPath(file, "", json);
		int schema = root.integer("schemaVersion", 0, Integer.MAX_VALUE);
		if (schema != SCHEMA) {
			throw root.error("schemaVersion", "schéma " + schema + " lu, " + SCHEMA + " attendu");
		}
		root.expect("mount", "fixed_forward");
		root.expect("guided", false);
		Map<String, DamageType> types = types(root);
		JsonPath mechanics = root.child("mechanics");
		Map<String, WeaponDef> weapons = weapons(root, types);
		JsonPath emp = mechanics.child("emp");
		emp.expect("allowStackDuringDisable", false);
		emp.expect("allowStackDuringImmunity", false);
		emp.expect("retargetOnImmunity", false);
		EmpState.Rules rules = new EmpState.Rules(emp.positive("thresholdPoints", 1e6), ticks(emp, "disableSeconds"),
			ticks(emp, "immunityAfterRecoverySeconds"), ticks(emp, "resetIfNoHitSeconds"));
		JsonPath disruption = mechanics.child("disruption");
		disruption.expect("stacks", false);
		disruption.expect("resetOnHit", false);
		return new Catalog(types, weapons, rules, mechanics.number("moduleOfflineAtIntegrityFraction", 0, 0.99), curve(mechanics.child("avaries")),
			reserve(mechanics.child("emergencyReserve")),
			new Disruption(disruption.integer("hitPauseTicks", 0, 72_000), disruption.integer("cooldownTicks", 0, 72_000)),
			relay(mechanics.child("loadShedding")), targeting(mechanics.child("targeting")), antiEmp(root.child("defense").child("antiEmp")),
			features(root.child("features")), mechanics.child("shieldReference").integer("hitPauseTicks", 0, 72_000));
	}

	/** Une durée en secondes doit tomber sur un nombre entier de ticks. */
	private static int ticks(JsonPath json, String key) {
		double value = json.number(key, 0, 3600) * 20;
		if (Math.abs(value - Math.rint(value)) > 1e-9) {
			throw json.error(key, "la durée doit correspondre à un nombre entier de ticks (multiple de 0,05 s)");
		}
		return (int) Math.rint(value);
	}

	private static Map<String, DamageType> types(JsonPath root) {
		JsonPath all = root.child("damageTypes");
		if (!all.object().keySet().equals(Set.copyOf(TYPE_IDS))) {
			throw root.error("damageTypes", "les 9 types attendus sont " + TYPE_IDS);
		}
		Map<String, DamageType> types = new LinkedHashMap<>();
		for (String id : TYPE_IDS) {
			JsonPath type = all.child(id);
			types.put(id, new DamageType(id, type.text("label"), type.positive("shieldMultiplier", 100), type.number("hullMultiplier", 0, 100)));
		}
		return Collections.unmodifiableMap(types);
	}

	private static Map<String, WeaponDef> weapons(JsonPath root, Map<String, DamageType> types) {
		Map<String, WeaponDef> weapons = new LinkedHashMap<>();
		Set<String> references = new LinkedHashSet<>();
		JsonPath heavy = root.child("experiments").child("heavyCannonShield");
		boolean trial = heavy.bool("enabled");
		heavy.expect("weaponId", "heavy_cannon");
		double override = heavy.positive("shieldMultiplierOverride", 100);
		for (int i = 0; i < root.array("weapons").size(); i++) {
			JsonPath json = root.item("weapons", i);
			String id = json.text("id");
			if (!WEAPON_IDS.contains(id)) {
				throw json.error("id", "arme inconnue « " + id + " »");
			}
			DamageType type = types.get(json.text("damageType"));
			if (type == null) {
				throw json.error("damageType", "type inconnu « " + json.text("damageType") + " »");
			}
			if (json.bool("reference") && !references.add(type.id())) {
				throw json.error("reference", "deux armes de référence pour le type " + type.id());
			}
			WeaponDef def = weapon(json, id, type, trial && id.equals("heavy_cannon") ? override : null);
			if (weapons.put(id, def) != null) {
				throw json.error("id", "identifiant présent deux fois");
			}
		}
		if (weapons.size() != WEAPON_IDS.size()) {
			throw root.error("weapons", WEAPON_IDS.size() + " armes attendues, " + weapons.size() + " lues");
		}
		if (references.size() != TYPE_IDS.size()) {
			throw root.error("weapons", "chaque type doit avoir une arme de référence");
		}
		return Collections.unmodifiableMap(weapons);
	}

	private static WeaponDef weapon(JsonPath json, String id, DamageType type, @Nullable Double override) {
		boolean hitscan = json.bool("hitscan");
		double speed = json.has("projectileSpeedMps") ? json.number("projectileSpeedMps", 0, 20_000) : 0;
		if (hitscan != (speed == 0)) {
			throw json.error("projectileSpeedMps", hitscan ? "un tir instantané a une vitesse de 0" : "vitesse positive attendue");
		}
		double rate = json.positive("shotsPerSecond", 20);
		double power = json.positive("powerAtFullRateKw", 1e6);
		double energy = json.has("energyPerShotKj") ? json.positive("energyPerShotKj", 1e7) : power / rate;
		JsonPath timing = json.child("timing");
		int series = timing.integer("seriesSize", 0, 10_000);
		int reload = timing.integer("seriesReloadTicks", 0, 72_000);
		if (series > 0 != reload > 0) {
			throw timing.error("seriesReloadTicks", "la taille de série et sa pause doivent être toutes deux nulles ou positives");
		}
		JsonPath effects = json.child("effects");
		for (String key : effects.object().keySet()) {
			if (!Set.of("blastRadiusBlocks", "falloff", "maxBlocks", "carryOver", "coneHalfAngleDeg", "empPoints", "empRadiusBlocks",
				"maxAffectedModules", "requiresShieldDown", "shieldRechargeDelayRule").contains(key)) {
				throw effects.error(key, "effet non pris en charge");
			}
		}
		double blast = effects.has("blastRadiusBlocks") ? effects.positive("blastRadiusBlocks", 32) : 0;
		if (blast > 0) {
			effects.expect("falloff", "linear");
		}
		int blocks = effects.has("maxBlocks") ? effects.integer("maxBlocks", 1, 64) : 1;
		if (blocks > 1) {
			effects.expect("carryOver", "unspentHullDamage");
		}
		double empPoints = effects.has("empPoints") ? effects.positive("empPoints", 1e6) : 0;
		if (empPoints > 0) {
			effects.expect("requiresShieldDown", true);
			if (effects.integer("maxAffectedModules", 1, 1) != 1) {
				throw effects.error("maxAffectedModules", "un seul module par tir");
			}
		}
		boolean disrupts = effects.has("shieldRechargeDelayRule");
		if (disrupts) {
			effects.expect("shieldRechargeDelayRule", "disruption");
		}
		return new WeaponDef(id, json.text("label"), type, json.number("damagePerProjectile", 0, 1e6), json.integer("projectilesPerShot", 1, 64),
			rate, json.positive("rangeM", 20_000), speed, hitscan, json.has("ammo"), blast, blocks,
			effects.has("coneHalfAngleDeg") ? effects.number("coneHalfAngleDeg", 0, 45) : 0, empPoints,
			empPoints > 0 ? effects.positive("empRadiusBlocks", 16) : 0, disrupts, override,
			new WeaponCycle.Spec(energy, power, series, reload, timing.integer("holdTicks", 0, 72_000), timing.integer("minIntervalTicks", 0, 72_000)));
	}

	private static DamageCurve curve(JsonPath json) {
		json.expect("onlyCompletedModules", true);
		JsonArray points = json.array("curvePercent");
		double[][] curve = new double[points.size()][];
		try {
			for (int i = 0; i < curve.length; i++) {
				JsonArray point = points.get(i).getAsJsonArray();
				curve[i] = new double[] {point.get(0).getAsDouble(), point.get(1).getAsDouble()};
			}
			return new DamageCurve(curve);
		} catch (RuntimeException exception) {
			throw json.error("curvePercent", "points [intégrité %, efficacité %] croissants de 0 à 100 attendus");
		}
	}

	private static Reserve reserve(JsonPath json) {
		List<Integer> presets = new ArrayList<>();
		for (JsonElement element : json.array("presetsPercent")) {
			int value = element.getAsInt();
			if (value < 0 || value > 95) {
				throw json.error("presetsPercent", value + " hors des bornes 0 à 95");
			}
			presets.add(value);
		}
		int def = json.integer("defaultPercent", 0, 95);
		if (!presets.contains(def)) {
			throw json.error("defaultPercent", def + " ne fait pas partie des seuils proposés " + presets);
		}
		return new Reserve(List.copyOf(presets), def, json.number("restartMarginPercent", 0, 50));
	}

	private static Relay relay(JsonPath json) {
		json.expect("requiresBlock", "load_shedding_relay");
		if (json.integer("activeControllersPerNetwork", 1, 1) != 1) {
			throw json.error("activeControllersPerNetwork", "un seul relais décideur par réseau");
		}
		return new Relay(json.positive("activeKw", 1e5), json.integer("stableTicksPerRestore", 1, 72_000));
	}

	private static Targeting targeting(JsonPath json) {
		JsonPath lead = json.child("lead");
		for (String forbidden : List.of("convergence", "autoAim", "autoFire", "guidance")) {
			lead.expect(forbidden, false);
		}
		lead.expect("manualFireWithoutTarget", true);
		JsonPath observation = json.child("observation");
		observation.expect("requireServerVisibility", true);
		observation.expect("allowForcedChunkLoads", false);
		List<Computer> computers = new ArrayList<>();
		for (int i = 0; i < json.array("models").size(); i++) {
			JsonPath model = json.item("models", i);
			String id = model.text("id");
			if (!COMPUTER_IDS.contains(id) || computers.stream().anyMatch(known -> known.id().equals(id))) {
				throw model.error("id", "trois identifiants distincts attendus : " + COMPUTER_IDS);
			}
			int level = switch (model.text("leadMode")) {
				case "none" -> 0;
				case "selected_weapon" -> 1;
				case "groups_by_ballistics" -> 2;
				default -> throw model.error("leadMode", "valeur inconnue");
			};
			boolean estimate = model.bool("shieldEstimate");
			if (estimate && level < 2) {
				throw model.error("shieldEstimate", "réservé au niveau militaire");
			}
			computers.add(new Computer(id, model.positive("activeKw", 1e5), level, estimate));
		}
		if (computers.size() != COMPUTER_IDS.size()) {
			throw json.error("models", "trois ordinateurs attendus");
		}
		return new Targeting(List.copyOf(computers), json.integer("baseMeasurementIntervalTicks", 1, 1200),
			observation.integer("shieldRoundingStepPercent", 1, 100));
	}

	private static AntiEmp antiEmp(JsonPath json) {
		json.expect("canTargetShips", false);
		if (json.array("targets").size() != 1 || !"emp_cannon".equals(json.array("targets").get(0).getAsString())) {
			throw json.error("targets", "seule l'impulsion du canon EMP est une cible");
		}
		int mode = switch (json.text("defaultMode")) {
			case "off" -> 0;
			case "economy" -> 1;
			case "full" -> 2;
			default -> throw json.error("defaultMode", "off, economy ou full attendu");
		};
		return new AntiEmp(json.positive("rangeM", 2000), json.number("coneFullAngleDegrees", 1, 360) / 2, json.integer("scanIntervalTicks", 1, 1200),
			json.integer("reactionTicks", 0, 1200), json.positive("interceptorSpeedMps", 20_000), json.number("activeIdleKw", 0, 1e6),
			json.positive("rechargeMaxKw", 1e6), json.positive("shotCostKj", 1e7), json.integer("minIntervalTicks", 1, 72_000),
			json.integer("roundsPerMagazine", 1, 1000), json.integer("reloadTicks", 1, 72_000), mode, json.positive("traverseDegreesPerSecond", 1e5));
	}

	private static Features features(JsonPath json) {
		json.expect("cloaking", false);
		json.expect("reveal", false);
		json.expect("alternativeAmmo", false);
		json.expect("shieldProvider", "spacecraft");
		return new Features(json.bool("pointDefense"), json.bool("emergencyReserve"), json.bool("trajectoryPreview"),
			json.bool("automaticLoadShedding"), json.bool("targetingComputers"));
	}
}
