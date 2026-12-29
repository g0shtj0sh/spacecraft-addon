package com.spacecraftcombat.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import net.minecraft.world.phys.Vec3;

/** Dispersion de la fragmentation, reproductible à partir de l'identifiant du tir. */
public final class Dispersion {
	private Dispersion() {
	}

	/** Directions unitaires réparties uniformément dans le cône ; un seul projectile suit exactement l'axe. */
	public static List<Vec3> cone(Vec3 axis, int count, double halfAngleDegrees, long seed) {
		List<Vec3> result = new ArrayList<>(count);
		if (count <= 1 && halfAngleDegrees <= 0) {
			result.add(axis);
			return result;
		}
		Vec3 side = Math.abs(axis.y) < 0.9 ? axis.cross(new Vec3(0, 1, 0)).normalize() : axis.cross(new Vec3(1, 0, 0)).normalize();
		Vec3 up = side.cross(axis);
		SplittableRandom random = new SplittableRandom(seed);
		double edge = 1 - Math.cos(Math.toRadians(halfAngleDegrees));
		for (int i = 0; i < count; i++) {
			double cos = 1 - random.nextDouble() * edge;
			double sin = Math.sqrt(Math.max(0, 1 - cos * cos));
			double turn = random.nextDouble() * Math.PI * 2;
			result.add(axis.scale(cos).add(side.scale(sin * Math.cos(turn))).add(up.scale(sin * Math.sin(turn))).normalize());
		}
		return result;
	}
}
