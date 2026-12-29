package com.spacecraftcombat.sim;

import java.util.ArrayList;
import java.util.List;

/**
 * Répartition des départs d'un sous-ensemble d'armes de même cadence (§ 4). Le temps du prochain départ garde sa fraction de tick ; une
 * inactivité ne donne jamais de rattrapage.
 */
public final class GroupSequencer {
	public enum Mode {
		SALVO, ALTERNATE, PAIR;

		public static Mode of(int ordinal) {
			return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : SALVO;
		}
	}

	private double next = Double.NEGATIVE_INFINITY;
	private long last = Long.MIN_VALUE;

	/**
	 * Armes à faire partir à ce tick.
	 *
	 * @param ready armes prêtes, dans l'ordre stable du groupe
	 * @param lastShots dernier départ de chaque arme prête (la plus ancienne part d'abord)
	 * @param count nombre d'armes disponibles du sous-ensemble (prêtes ou en recharge)
	 * @param interval délai nominal entre deux tirs d'une arme, en ticks
	 */
	public <T> List<T> pick(Mode mode, List<T> ready, List<Long> lastShots, int count, double interval, long now) {
		if (ready.isEmpty() || now == last) {
			return List.of();
		}
		if (mode == Mode.SALVO || count <= 1) {
			next = now + interval;
			last = now;
			return List.copyOf(ready);
		}
		if (now + 1e-9 < next) {
			return List.of();
		}
		int width = mode == Mode.PAIR ? 2 : 1;
		int departures = (count + width - 1) / width;
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < ready.size(); i++) {
			order.add(i);
		}
		order.sort((a, b) -> Long.compare(lastShots.get(a), lastShots.get(b)));
		List<T> chosen = new ArrayList<>(width);
		for (int i = 0; i < Math.min(width, order.size()); i++) {
			chosen.add(ready.get(order.get(i)));
		}
		double step = interval / departures;
		next = (now - next < 1 ? next : now) + step;
		last = now;
		return chosen;
	}
}
