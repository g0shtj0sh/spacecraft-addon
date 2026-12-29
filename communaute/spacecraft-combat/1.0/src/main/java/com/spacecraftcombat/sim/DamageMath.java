package com.spacecraftcombat.sim;

/** Formules de dégâts du cahier des charges (§ 5), sans dépendance au jeu. */
public final class DamageMath {
	private DamageMath() {
	}

	/** Résultat d'une absorption : points de bouclier dépensés et dégâts bruts restants. */
	public record Absorption(double shieldCost, double rawLeft) {
	}

	/** Une seule absorption : {@code coût = min(S, D × mB × a)}, {@code reste = max(0, D − coût / mB)}. */
	public static Absorption absorb(double damage, double shieldPoints, double shieldMultiplier, double intercepted) {
		if (shieldPoints <= 0 || shieldMultiplier <= 0 || intercepted <= 0 || damage <= 0) {
			return new Absorption(0, Math.max(0, damage));
		}
		double cost = Math.min(shieldPoints, damage * shieldMultiplier * Math.min(1, intercepted));
		return new Absorption(cost, Math.max(0, damage - cost / shieldMultiplier));
	}

	/** Fraction interceptée native d'un champ actif (§ 6) : {@code min(1, 0,5 + q) × (0,5 + 0,5 × p)}. */
	public static double shieldShare(double charge, double power) {
		return Math.min(1, 0.5 + charge) * (0.5 + 0.5 * Math.min(1, power));
	}

	/** Décroissance linéaire d'un souffle, mesurée au point le plus proche du volume touché. */
	public static double blast(double damage, double distance, double radius) {
		return radius <= 0 ? 0 : damage * Math.max(0, 1 - distance / radius);
	}

	/** Distance d'un point au cube unité de la case {@code (x, y, z)}. */
	public static double distanceToCell(double px, double py, double pz, int x, int y, int z) {
		double dx = Math.max(0, Math.max(x - px, px - (x + 1)));
		double dy = Math.max(0, Math.max(y - py, py - (y + 1)));
		double dz = Math.max(0, Math.max(z - pz, pz - (z + 1)));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/**
	 * Budget physique d'un obus perforant : les PV de chaque bloc rencontré sont retirés du budget ; arrêt au premier survivant ou après
	 * {@code maxBlocks}. Renvoie les dégâts de chaque bloc (0 après l'arrêt).
	 */
	public static double[] penetrate(double budget, double[] integrity, int maxBlocks) {
		double[] dealt = new double[integrity.length];
		double left = budget;
		for (int i = 0; i < integrity.length && i < maxBlocks && left > 0; i++) {
			dealt[i] = Math.min(left, integrity[i]);
			left -= dealt[i];
			if (dealt[i] < integrity[i]) {
				break;
			}
		}
		return dealt;
	}
}
