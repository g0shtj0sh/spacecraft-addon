package com.spacecraftcombat.sim;

/**
 * Cycle d'un exemplaire d'arme (§ 3 et § 8) : charge électrique, série, maintien. La cadence découle uniquement de l'intégration des kJ
 * reçus ; aucune horloge ne la réduit une seconde fois. Les temps sont en ticks serveur.
 */
public final class WeaponCycle {
	private static final double TOLERANCE = 1e-7;

	/** Réglages figés d'une arme. */
	public record Spec(double energyPerShotKj, double powerKw, int seriesSize, int seriesReloadTicks, int holdTicks, int minIntervalTicks) {
		/** Temps électrique d'un tir en ticks à une puissance donnée. */
		public double intervalTicks(double suppliedKw) {
			double electric = suppliedKw <= 0 ? Double.POSITIVE_INFINITY : energyPerShotKj / suppliedKw * 20;
			return Math.max(electric, minIntervalTicks) + holdTicks;
		}

		/** Cadence soutenue en tirs par seconde, pauses de série comprises. */
		public double sustained(double suppliedKw) {
			double interval = intervalTicks(suppliedKw);
			int n = Math.max(1, seriesSize);
			double last = Math.max(interval, seriesReloadTicks);
			return 20 * n / ((n - 1) * interval + last);
		}
	}

	/** État de l'arme pour l'affichage. */
	public enum Phase {
		READY, CHARGING, SERIES_PAUSE, HOLDING
	}

	private double charge;
	private int seriesShots;
	private long lastShot = Long.MIN_VALUE;
	private long holdStart = Long.MIN_VALUE;
	private long holdSeen = Long.MIN_VALUE;

	public double charge() {
		return charge;
	}

	public int seriesShots() {
		return seriesShots;
	}

	public long lastShot() {
		return lastShot;
	}

	/** Rétablit un état sauvegardé ; le maintien n'est jamais restauré. */
	public void restore(double charge, int seriesShots, long lastShot) {
		this.charge = Double.isFinite(charge) ? Math.max(0, charge) : 0;
		this.seriesShots = Math.max(0, seriesShots);
		this.lastShot = lastShot;
		cancelHold();
	}

	public boolean charged(Spec spec) {
		return charge + TOLERANCE * Math.max(1, spec.energyPerShotKj()) >= spec.energyPerShotKj();
	}

	/** Demande de recharge en kW ; une arme pleine ne demande rien. */
	public double demandKw(Spec spec, double efficiency) {
		return charged(spec) ? 0 : spec.powerKw() * Math.max(0, efficiency);
	}

	/** Intègre la puissance réellement livrée pendant ce tick. */
	public void deliver(double kw) {
		if (kw > 0 && Double.isFinite(kw)) {
			charge += kw / 20;
		}
	}

	/** Une arme pleine qui n'a pas tiré à ce tick perd le reliquat : aucun crédit à l'arrêt. */
	public void settle(Spec spec) {
		if (charge > spec.energyPerShotKj()) {
			charge = spec.energyPerShotKj();
		}
	}

	/** Remet la série à zéro après la pause ou un arrêt volontaire assez long. */
	public void refreshSeries(Spec spec, long now) {
		if (seriesShots > 0 && (spec.seriesSize() <= 0 || sinceShot(now) >= spec.seriesReloadTicks())) {
			seriesShots = 0;
		}
	}

	private long sinceShot(long now) {
		// Une horloge qui recule (monde restauré) ne bloque jamais l'arme plus longtemps que sa pause.
		return lastShot == Long.MIN_VALUE || now < lastShot ? Long.MAX_VALUE : now - lastShot;
	}

	/** Prête à partir, hors maintien : chargée, série disponible, intervalle minimal écoulé. */
	public boolean ready(Spec spec, long now) {
		refreshSeries(spec, now);
		return charged(spec) && (spec.seriesSize() <= 0 || seriesShots < spec.seriesSize()) && sinceShot(now) >= spec.minIntervalTicks();
	}

	/** Ticks avant la fin de la pause de série, 0 hors pause. */
	public long seriesPause(Spec spec, long now) {
		refreshSeries(spec, now);
		return spec.seriesSize() > 0 && seriesShots >= spec.seriesSize() ? Math.max(0, spec.seriesReloadTicks() - sinceShot(now)) : 0;
	}

	/**
	 * Fait avancer le maintien à ce tick, commande tenue et conditions vraies. Vrai quand le départ est permis. Un tick sans appel (ou
	 * {@link #cancelHold}) remet le compteur à zéro.
	 */
	public boolean hold(Spec spec, long now) {
		if (!ready(spec, now)) {
			cancelHold();
			return false;
		}
		if (spec.holdTicks() <= 0) {
			return true;
		}
		if (holdStart == Long.MIN_VALUE || now != holdSeen && now != holdSeen + 1) {
			holdStart = now;
		}
		holdSeen = now;
		return now - holdStart >= spec.holdTicks();
	}

	public void cancelHold() {
		holdStart = Long.MIN_VALUE;
		holdSeen = Long.MIN_VALUE;
	}

	/** Ticks de maintien accomplis à ce tick. */
	public int held(long now) {
		return holdStart == Long.MIN_VALUE || now - holdSeen > 1 ? 0 : (int) (now - holdStart);
	}

	/** Enregistre un départ : débite exactement un tir et avance la série. */
	public void shoot(Spec spec, long now) {
		refreshSeries(spec, now);
		charge = Math.max(0, charge - spec.energyPerShotKj());
		seriesShots++;
		lastShot = now;
		cancelHold();
	}

	public Phase phase(Spec spec, long now) {
		if (held(now) > 0) {
			return Phase.HOLDING;
		}
		if (seriesPause(spec, now) > 0) {
			return Phase.SERIES_PAUSE;
		}
		return ready(spec, now) ? Phase.READY : Phase.CHARGING;
	}
}
