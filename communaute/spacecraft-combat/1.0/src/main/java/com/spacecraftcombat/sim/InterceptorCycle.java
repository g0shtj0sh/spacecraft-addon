package com.spacecraftcombat.sim;

/** Cadence et chargeur de la tourelle anti-IEM (§ 6) : 60 ticks entre départs, 160 ticks après le quatrième. */
public final class InterceptorCycle {
	private long lastShot = Long.MIN_VALUE;
	private int fired;

	public boolean ready(long now, int minInterval, int magazine, int reload) {
		return lastShot == Long.MIN_VALUE || now < lastShot || now - lastShot >= (fired >= magazine ? reload : minInterval);
	}

	public void shoot(long now, int magazine) {
		fired = fired >= magazine ? 1 : fired + 1;
		lastShot = now;
	}

	public int left(int magazine) {
		return Math.max(0, magazine - fired);
	}

	public long wait(long now, int minInterval, int magazine, int reload) {
		return ready(now, minInterval, magazine, reload) ? 0 : (fired >= magazine ? reload : minInterval) - (now - lastShot);
	}

	public long lastShot() {
		return lastShot;
	}

	public int fired() {
		return fired;
	}

	public void restore(long lastShot, int fired) {
		this.lastShot = lastShot;
		this.fired = Math.max(0, fired);
	}
}
