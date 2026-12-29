package com.spacecraftcombat.weapon;

import java.util.Locale;

/** Raison affichée pour une arme, de la plus favorable à la plus bloquante. */
public enum ArmState {
	READY(false), HOLDING(false), CHARGING(false), SERIES(false), CONDITION(false), NO_POWER(true), NO_AMMO(true), RESERVE(true), FLEE(true), ORIENTATION(
		true), EMP(true), DISABLED(true), OFFLINE(true);

	private final boolean bad;

	ArmState(boolean bad) {
		this.bad = bad;
	}

	public boolean bad() {
		return bad;
	}

	public String key() {
		return "gui.spacecraft_combat.state." + name().toLowerCase(Locale.ROOT);
	}

	public static ArmState of(int ordinal) {
		ArmState[] values = values();
		return values[Math.floorMod(ordinal, values.length)];
	}
}
