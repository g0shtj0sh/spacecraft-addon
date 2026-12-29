package com.spacecraftcombat.sim;

/**
 * Décision du relais de délestage (§ 8), sur des groupes rangés du premier sacrifié au dernier. Coupures immédiates, retours un groupe à
 * la fois après une période stable, du plus important au moins important.
 */
public final class LoadShedder {
	private double[] caps = new double[0];
	private int restoring = -1;
	private int stable;

	/** Plafond en kW par groupe ; l'infini signifie « aucune limite ». */
	public double cap(int group) {
		return group >= 0 && group < caps.length ? caps[group] : Double.POSITIVE_INFINITY;
	}

	/** Ticks avant le prochain retour, −1 si rien n'est en cours. */
	public int waiting(double efficiency, int baseTicks) {
		return restoring < 0 ? -1 : Math.max(0, delay(efficiency, baseTicks) - stable);
	}

	public static int delay(double efficiency, int baseTicks) {
		return efficiency <= 0 ? Integer.MAX_VALUE : (int) Math.ceil(baseTicks / efficiency - 1e-9);
	}

	public void clear() {
		caps = new double[0];
		restoring = -1;
		stable = 0;
	}

	/**
	 * Un tick de décision.
	 *
	 * @param available puissance mobilisable en kW
	 * @param fixed demandes protégées ou incompressibles en kW
	 * @param demands demande potentielle de chaque groupe, avant les plafonds du relais
	 * @param binary groupes qui ne savent que s'arrêter en entier
	 */
	public void update(double available, double fixed, double[] demands, boolean[] binary, double efficiency, int baseTicks) {
		int n = demands.length;
		if (caps.length != n) {
			caps = new double[n];
			java.util.Arrays.fill(caps, Double.POSITIVE_INFINITY);
			restoring = -1;
			stable = 0;
		}
		double total = fixed;
		for (int i = 0; i < n; i++) {
			total += Math.min(demands[i], caps[i]);
		}
		double missing = total - available;
		if (missing > 1e-6) {
			for (int i = 0; i < n && missing > 1e-6; i++) {
				double served = Math.min(demands[i], caps[i]);
				if (served <= 0) {
					continue;
				}
				double cut = binary[i] ? served : Math.min(served, missing);
				caps[i] = served - cut;
				missing -= cut;
			}
			restoring = -1;
			stable = 0;
			return;
		}
		double margin = -missing;
		int candidate = -1;
		for (int i = n - 1; i >= 0; i--) {
			if (caps[i] == Double.POSITIVE_INFINITY) {
				continue;
			}
			double needed = demands[i] - Math.min(demands[i], caps[i]);
			if (needed <= 1e-6 || margin > 1e-6 && (!binary[i] || margin + 1e-6 >= needed)) {
				candidate = i;
				break;
			}
			if (binary[i]) {
				continue;
			}
			break;
		}
		if (candidate < 0) {
			restoring = -1;
			stable = 0;
			return;
		}
		if (candidate != restoring) {
			restoring = candidate;
			stable = 0;
		}
		if (++stable >= delay(efficiency, baseTicks)) {
			double served = Math.min(demands[candidate], caps[candidate]);
			double needed = demands[candidate] - served;
			caps[candidate] = margin + 1e-6 >= needed ? Double.POSITIVE_INFINITY : served + margin;
			restoring = -1;
			stable = 0;
		}
	}
}
