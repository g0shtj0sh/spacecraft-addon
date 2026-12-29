package com.spacecraftcombat.sim;

/** Courbe d'avarie (§ 7) : efficacité en fonction de l'intégrité, interpolée linéairement entre les points. */
public final class DamageCurve {
	public static final DamageCurve DEFAULT = new DamageCurve(new double[][] {{0, 0}, {10, 0}, {20, 25}, {30, 40}, {40, 55}, {50, 70},
		{60, 80}, {70, 90}, {80, 95}, {90, 100}, {100, 100}});
	private final double[][] points;

	/** Points {@code [intégrité %, efficacité %]} triés par intégrité croissante, de 0 à 100. */
	public DamageCurve(double[][] points) {
		if (points.length < 2 || points[0][0] != 0 || points[points.length - 1][0] != 100) {
			throw new IllegalArgumentException("la courbe doit aller de 0 à 100 %");
		}
		for (int i = 0; i < points.length; i++) {
			if (points[i].length != 2 || !(points[i][1] >= 0 && points[i][1] <= 100) || i > 0 && !(points[i][0] > points[i - 1][0])) {
				throw new IllegalArgumentException("point de courbe invalide au rang " + i);
			}
		}
		this.points = points;
	}

	/** Efficacité entre 0 et 1 pour une intégrité entre 0 et 1. */
	public double efficiency(double integrity) {
		if (!(integrity > 0)) {
			return points[0][1] / 100;
		}
		double percent = Math.min(100, integrity * 100);
		for (int i = 1; i < points.length; i++) {
			if (percent <= points[i][0]) {
				double span = points[i][0] - points[i - 1][0];
				double part = (percent - points[i - 1][0]) / span;
				double value = (points[i - 1][1] + part * (points[i][1] - points[i - 1][1])) / 100;
				return value < 1e-9 ? 0 : value;
			}
		}
		return points[points.length - 1][1] / 100;
	}
}
