package com.spacecraftcombat.sim;

/** Répartition pondérée d'un budget entre des demandes (§ 8). */
public final class PowerShare {
	private PowerShare() {
	}

	/** Vérifie et normalise des poids : refuse négatif, non fini et tout nul. */
	public static double[] normalize(double[] weights) {
		double sum = 0;
		for (double weight : weights) {
			if (!Double.isFinite(weight) || weight < 0) {
				throw new IllegalArgumentException("poids invalide : " + weight);
			}
			sum += weight;
		}
		if (!(sum > 0) || !Double.isFinite(sum)) {
			throw new IllegalArgumentException("tous les poids sont nuls");
		}
		double[] result = new double[weights.length];
		for (int i = 0; i < weights.length; i++) {
			result[i] = weights[i] / sum;
		}
		return result;
	}

	/** Prorata des poids positifs, plafonné par la demande, reliquat redistribué. Un poids nul bloque la catégorie. */
	public static double[] allocate(double budget, double[] demands, double[] weights) {
		int n = demands.length;
		double[] given = new double[n];
		double left = Math.max(0, budget);
		boolean[] closed = new boolean[n];
		for (int round = 0; round <= n && left > 1e-12; round++) {
			double sum = 0;
			for (int i = 0; i < n; i++) {
				if (!closed[i] && weights[i] > 0 && demands[i] > given[i]) {
					sum += weights[i];
				} else {
					closed[i] = true;
				}
			}
			if (sum <= 0) {
				break;
			}
			boolean capped = false;
			for (int i = 0; i < n; i++) {
				if (!closed[i] && demands[i] <= left * weights[i] / sum + 1e-12) {
					capped = true;
				}
			}
			double spent = 0;
			for (int i = 0; i < n; i++) {
				if (closed[i]) {
					continue;
				}
				double share = left * weights[i] / sum;
				if (!capped) {
					given[i] = share;
					spent += share;
				} else if (demands[i] <= share + 1e-12) {
					given[i] = demands[i];
					spent += demands[i];
					closed[i] = true;
				}
			}
			left = Math.max(0, left - spent);
			if (!capped) {
				break;
			}
		}
		return given;
	}
}
