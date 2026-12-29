package com.spacecraftcombat.sim;

/** Verrou de la réserve électrique d'urgence (§ 8), avec marge de reprise. */
public final class ReserveLatch {
	private boolean suspended;

	public boolean suspended() {
		return suspended;
	}

	public void restore(boolean suspended) {
		this.suspended = suspended;
	}

	/** Met à jour le verrou. Fractions entre 0 et 1 ; capacité en kWh. */
	public boolean update(double charge, double threshold, double margin, double capacityKwh) {
		if (threshold <= 0 || capacityKwh <= 0) {
			suspended = false;
		} else if (charge <= threshold + 1e-12) {
			suspended = true;
		} else if (charge + 1e-12 >= Math.min(1, threshold + margin)) {
			suspended = false;
		}
		return suspended;
	}

	/** Un changement explicite de seuil recalcule le verrou sans mémoire. */
	public void reset(double charge, double threshold, double capacityKwh) {
		suspended = threshold > 0 && capacityKwh > 0 && charge <= threshold + 1e-12;
	}

	/** Puissance de décharge au-dessus du seuil pendant un tick, en kW : marge en kWh × 72 000. */
	public static double marginKw(double storedKwh, double capacityKwh, double threshold) {
		return Math.max(0, storedKwh - capacityKwh * threshold) * 72_000;
	}
}
