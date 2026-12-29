package com.spacecraftcombat.sim;

/** Charge, panne et immunité EMP d'un seul exemplaire de module (§ 6). */
public final class EmpState {
	/** Réglages EMP en points et en ticks. */
	public record Rules(double threshold, int disableTicks, int immunityTicks, int windowTicks) {
		public static final Rules DEFAULT = new Rules(400, 60, 160, 100);
	}

	public enum Result {
		IGNORED, CHARGED, DISABLED
	}

	/** Assez loin pour une soustraction sans débordement. */
	static final long NEVER = Long.MIN_VALUE / 4;
	private double points;
	private long lastHit;
	private long disabledUntil = NEVER;
	private long immuneUntil = NEVER;
	private long shotA = Long.MIN_VALUE;
	private long shotB = Long.MIN_VALUE;

	public Result hit(Rules rules, double added, long now, long shotId) {
		if (shotId == shotA || shotId == shotB || now < immuneUntil) {
			return Result.IGNORED;
		}
		if (points > 0 && now - lastHit >= rules.windowTicks()) {
			points = 0;
		}
		shotB = shotA;
		shotA = shotId;
		points += added;
		lastHit = now;
		if (points + 1e-9 < rules.threshold()) {
			return Result.CHARGED;
		}
		points = 0;
		disabledUntil = now + rules.disableTicks();
		immuneUntil = disabledUntil + rules.immunityTicks();
		return Result.DISABLED;
	}

	public boolean disabled(long now) {
		return now < disabledUntil;
	}

	public boolean immune(long now) {
		return now >= disabledUntil && now < immuneUntil;
	}

	public double points(Rules rules, long now) {
		return points > 0 && now - lastHit < rules.windowTicks() ? points : 0;
	}

	/** Vrai quand l'état ne contient plus rien d'utile. */
	public boolean expired(Rules rules, long now) {
		return now >= immuneUntil && points(rules, now) <= 0;
	}

	public long disabledUntil() {
		return disabledUntil;
	}

	public long immuneUntil() {
		return immuneUntil;
	}

	public long[] save() {
		return new long[] {Double.doubleToLongBits(points), lastHit, disabledUntil, immuneUntil};
	}

	public static EmpState load(long[] saved) {
		EmpState state = new EmpState();
		if (saved.length == 4) {
			double points = Double.longBitsToDouble(saved[0]);
			state.points = Double.isFinite(points) ? Math.max(0, points) : 0;
			state.lastHit = saved[1];
			state.disabledUntil = saved[2];
			state.immuneUntil = saved[3];
		}
		return state;
	}
}
