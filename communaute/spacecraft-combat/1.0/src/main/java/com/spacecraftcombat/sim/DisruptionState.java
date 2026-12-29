package com.spacecraftcombat.sim;

/** Échéances du disrupteur pour un vaisseau défendu (§ 6). */
public final class DisruptionState {
	private long resumeAt = EmpState.NEVER;
	private long nextAllowed = EmpState.NEVER;

	/** Applique l'effet si le verrou est passé ; l'appelant vérifie que le champ a absorbé et survit. */
	public boolean apply(long now, int pauseTicks, int cooldownTicks) {
		if (now < nextAllowed) {
			return false;
		}
		resumeAt = now + pauseTicks;
		nextAllowed = now + cooldownTicks;
		return true;
	}

	public long resumeAt() {
		return resumeAt;
	}

	public long nextAllowed() {
		return nextAllowed;
	}

	public void restore(long resumeAt, long nextAllowed) {
		this.resumeAt = resumeAt;
		this.nextAllowed = nextAllowed;
	}

	/** Fusion de deux champs : aucun cumul, seulement l'échéance la plus tardive. */
	public void merge(DisruptionState other) {
		resumeAt = Math.max(resumeAt, other.resumeAt);
		nextAllowed = Math.max(nextAllowed, other.nextAllowed);
	}
}
