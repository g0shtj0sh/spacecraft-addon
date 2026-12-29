package com.spacecraftcombat.sim;

/** Résolution cinématique du repère d'avance (§ 9.4), à vitesse relative constante. */
public final class LeadSolver {
	private LeadSolver() {
	}

	/** Temps de vol en secondes, ou {@code NaN} sans solution : plus petite racine strictement positive de {@code ‖r + u t‖ = v t}. */
	public static double time(double rx, double ry, double rz, double ux, double uy, double uz, double speed) {
		double a = ux * ux + uy * uy + uz * uz - speed * speed;
		double b = 2 * (rx * ux + ry * uy + rz * uz);
		double c = rx * rx + ry * ry + rz * rz;
		if (!(speed > 0) || !Double.isFinite(a) || !Double.isFinite(b) || !Double.isFinite(c) || c <= 1e-12) {
			return Double.NaN;
		}
		if (Math.abs(a) <= 1e-9 * speed * speed) {
			return positive(-c / b);
		}
		double discriminant = b * b - 4 * a * c;
		if (discriminant < 0) {
			if (discriminant < -1e-9 * b * b) {
				return Double.NaN;
			}
			discriminant = 0;
		}
		// Forme stable : pas de soustraction de deux nombres voisins.
		double q = -0.5 * (b + Math.copySign(Math.sqrt(discriminant), b));
		double first = positive(q / a);
		double second = q == 0 ? Double.NaN : positive(c / q);
		if (Double.isNaN(first)) {
			return second;
		}
		return Double.isNaN(second) ? first : Math.min(first, second);
	}

	private static double positive(double t) {
		return Double.isFinite(t) && t > 0 ? t : Double.NaN;
	}
}
