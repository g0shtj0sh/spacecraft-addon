package com.spacecraftcombat.data;

import com.spacecraftcombat.sim.WeaponCycle;
import org.jspecify.annotations.Nullable;

/** Définition immuable d'une arme du catalogue. Les tirs déjà partis gardent la leur après un rechargement de la configuration. */
public record WeaponDef(String id, String label, DamageType type, double damage, int projectiles, double rate, double range, double speed,
	boolean hitscan, boolean usesAmmo, double blastRadius, int maxBlocks, double coneHalfAngleDeg, double empPoints, double empRadius,
	boolean disrupts, @Nullable Double shieldOverride, WeaponCycle.Spec spec) {
	/** Coefficient contre le bouclier ; l'essai du canon lourd remplace celui du type, sans jamais se multiplier avec lui. */
	public double shieldMultiplier() {
		return shieldOverride != null ? shieldOverride : type.shieldMultiplier();
	}

	public double hullMultiplier() {
		return type.hullMultiplier();
	}

	public boolean explosive() {
		return blastRadius > 0;
	}

	/** DPS brut soutenu à puissance nominale (§ 11). */
	public double sustainedDps() {
		return damage * projectiles * spec.sustained(spec.powerKw());
	}

	/** Type de dégâts et ses deux coefficients. */
	public record DamageType(String id, String label, double shieldMultiplier, double hullMultiplier) {
	}
}
