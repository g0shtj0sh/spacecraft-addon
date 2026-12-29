package com.spacecraftcombat.content;

import com.spacecraft.registry.ModItems;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/**
 * Tableau de réglage des blocs de l'addon : composants dans l'ordre de montage, durée de soudure et masse. Les composants fixent aussi les
 * PV du bloc. Valeurs calées sur les armes voisines de SpaceCraft ; {@code docs/configuration.md} en donne le détail.
 */
public final class BuildCosts {
	/** L'élément {@code critical} de la liste (en partant de 0) porte le seuil critique natif. */
	public record Cost(float seconds, double massKg, List<Part> parts, int critical) {
	}

	public record Part(Item item, int count) {
	}

	private static final Map<String, Cost> TABLE = new LinkedHashMap<>();

	private BuildCosts() {
	}

	private static Item item(char code) {
		return switch (code) {
			case 's' -> ModItems.STEEL_PLATE;
			case 'c' -> ModItems.CONSTRUCTION_COMPONENT;
			case 'g' -> ModItems.METAL_GRID;
			case 't' -> ModItems.SMALL_STEEL_TUBE;
			case 'T' -> ModItems.LARGE_STEEL_TUBE;
			case 'm' -> ModItems.MOTOR;
			case 'o' -> ModItems.COMPUTER;
			case 'd' -> ModItems.DISPLAY;
			case 'v' -> ModItems.BULLETPROOF_GLASS;
			case 'p' -> ModItems.POWER_CELL;
			case 'r' -> ModItems.REACTOR_COMPONENT;
			case 'e' -> ModItems.DETECTOR_COMPONENT;
			case 'S' -> ModItems.SUPERCONDUCTOR;
			case 'h' -> ModItems.THRUSTER_COMPONENT;
			default -> throw new IllegalArgumentException("composant inconnu : " + code);
		};
	}

	/** Liste courte : lettre du composant puis nombre ; « ! » marque l'élément critique. */
	private static void put(String id, double seconds, double massKg, String list) {
		java.util.ArrayList<Part> parts = new java.util.ArrayList<>();
		int critical = -1;
		for (String word : list.split(" ")) {
			boolean mark = word.endsWith("!");
			String clean = mark ? word.substring(0, word.length() - 1) : word;
			if (mark) {
				critical = parts.size();
			}
			parts.add(new Part(item(clean.charAt(0)), Integer.parseInt(clean.substring(1))));
		}
		TABLE.put(id, new Cost((float) seconds, massKg, List.copyOf(parts), critical));
	}

	private static void fill() {
		// Armes de deux cases.
		put("heavy_machinegun", 10, 1800, "s3 c2 t4 m1! o1 s2");
		put("autocannon", 12, 2200, "s3 c3 T1 t2 m2! o1 s2");
		put("ion_cannon", 12, 1500, "s2 c3 p2 S1 o2! s2");
		put("light_laser", 10, 1200, "s2 c2 p1 v1 e1 o3! s2");
		put("light_plasma", 12, 1600, "s2 c2 p4 T1 S2 o3! s1");
		put("medium_plasma", 16, 2200, "s4 c3 p3 T1 S2 o3! s2");
		put("light_missile", 10, 1400, "s3 c2 T2 m1! o1 s1");
		put("artillery", 16, 3000, "s5 c3 T2 m2! o2 s2");
		put("flak", 12, 2200, "s3 c3 T1 t4 m1! o1 s2");
		put("emp_cannon", 16, 1800, "s2 c2 p3 e1 S2 h3 o6! s1");
		put("disruptor", 16, 1800, "s2 c2 p3 e2 S2 h3 o6! s1");
		put(CombatContent.ANTI_EMP, 12, 1200, "s1 c2 t1 e1 m1 o5! s1");
		// Armes de huit cases.
		put("heavy_cannon", 24, 7000, "s8 c3 T2 m2! o1 s4");
		put("heavy_ion", 24, 5500, "s6 c3 p3 S3 o3! s4");
		put("heavy_laser", 24, 5000, "s6 c3 p3 v2 e2 S1 o4! s4");
		put("heavy_plasma", 26, 6500, "s7 c3 p4 T1 S3 o4! s4");
		put("heavy_missile", 24, 6000, "s7 c3 T2 g1 m2! o2 s4");
		put("torpedo", 28, 8000, "s8 c3 T4 g2 m2! o2 s4");
		put("railgun", 30, 6000, "s5 c4 p8 T3 S6 h6 o8! s2");
		// Électronique d'une case.
		put(CombatContent.DISTRIBUTOR, 10, 700, "s1 c2 g1 p1 o10! s1");
		put(CombatContent.RELAY, 10, 700, "s1 c2 t2 p1 d1 o5! s1");
		put("targeting_computer_basic", 8, 400, "c1 e1 d1 o5! s1");
		put("targeting_computer_advanced", 12, 600, "s1 c2 e2 d2 o10! s1");
		put("targeting_computer_military", 18, 900, "s2 c3 e3 S2 d2 o20! s1");
		// Le générateur créatif est son propre et unique composant : rien ne permet de le fabriquer en survie.
		TABLE.put(CombatContent.CREATIVE_GENERATOR,
			new Cost(1, 2500, List.of(new Part(CombatContent.block(CombatContent.CREATIVE_GENERATOR).asItem(), 1)), 0));
	}

	public static synchronized Map<String, Cost> table() {
		if (TABLE.isEmpty()) {
			fill();
		}
		return TABLE;
	}

	public static @Nullable Cost of(String id) {
		return table().get(id);
	}
}
