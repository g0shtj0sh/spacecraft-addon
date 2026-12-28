package fr.spacedeco.neon;

/** Un trait de néon vu de face : la distance d'un point au milieu du tube, en pixels. */
@FunctionalInterface
public interface NeonPath {
	float FAR = 99;

	float at(float u, float v);

	static NeonPath across(float from, float to, float v) {
		return (x, y) -> Math.max(Math.abs(y - v), Math.max(from - x, x - to));
	}

	static NeonPath along(float from, float to, float u) {
		return (x, y) -> Math.max(Math.abs(x - u), Math.max(from - y, y - to));
	}

	static NeonPath slant(float u0, float v0, float u1, float v1) {
		float length = (float) Math.hypot(u1 - u0, v1 - v0), eu = (u1 - u0) / length, ev = (v1 - v0) / length;
		return (x, y) -> {
			float t = (x - u0) * eu + (y - v0) * ev;
			return t < -0.01F || t > length + 0.01F ? FAR : Math.abs((x - u0) * ev - (y - v0) * eu);
		};
	}

	static NeonPath circle(float u, float v, float radius) {
		return (x, y) -> (float) Math.abs(Math.hypot(x - u, y - v) - radius);
	}

	static NeonPath disc(float u, float v, float radius) {
		return (x, y) -> (float) Math.max(0, Math.hypot(x - u, y - v) - radius);
	}

	static NeonPath wave() {
		return (x, y) -> {
			double best = FAR;
			for (double t = -2; t <= 34; t += 0.5) {
				best = Math.min(best, Math.hypot(x - t, y - 16 - 7.5 * Math.sin(t / 16 * Math.PI)));
			}
			return (float) best;
		};
	}
}
