package fr.spacebounty;

import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * La zone d'une traque. Règle : tant que la cible reste au même endroit, une nouvelle zone n'apprend rien de plus que la
 * plus petite déjà montrée. Recouper plusieurs relevés ne sert donc à rien, même à plusieurs chasseurs.
 */
final class Zone {
	record Circle(double x, double z, double r) {
		boolean has(double px, double pz) {
			return Math.hypot(px - x, pz - z) <= r;
		}
	}

	/** La plus petite zone montrée depuis que la cible est là, et celle que voit le chasseur actuel. */
	private Circle core, shown;
	private UUID hunter;
	private String world = "";
	private double lastX, lastZ;
	private long lastAt;
	long next;
	/** La cible a disparu : rien à montrer avant le prochain relevé. */
	boolean hidden;
	Signal signal = Signal.LOST;

	/** Un relevé est dû : à l'heure prévue, pour un nouveau chasseur, ou plus tôt si la cible file ou change de monde. */
	boolean due(UUID who, String where, double x, double z, long now, BountyConfig config) {
		if (core == null || !who.equals(hunter) || now >= next) {
			return true;
		}
		long since = now - lastAt;
		return since >= config.fastUpdateSeconds * 1000L && (!where.equals(world) || Math.hypot(x - lastX, z - lastZ) >= config.fastSpeed * since / 1000.0);
	}

	Circle scan(UUID who, String where, double x, double z, double distance, long now, BountyConfig config, RandomGenerator random) {
		double r = Math.clamp(distance / 2, config.zoneMin, config.zoneMax);
		if (core == null || !where.equals(world) || !core.has(x, z)) {
			// Un nouvel endroit : la cible est quelque part dans la zone, jamais forcément au centre.
			core = shown = around(x, z, r * 0.85, r, random);
		} else if (r < core.r) {
			core = shown = inside(x, z, r, random);
		} else if (!who.equals(hunter)) {
			// Un autre chasseur, plus loin : sa zone englobe l'ancienne, elle ne la recoupe pas.
			shown = around(core.x, core.z, r - core.r, r, random);
		} else if (r < shown.r) {
			double part = (r - core.r) / (shown.r - core.r);
			shown = new Circle(core.x + (shown.x - core.x) * part, core.z + (shown.z - core.z) * part, r);
		}
		hunter = who;
		world = where;
		lastX = x;
		lastZ = z;
		lastAt = now;
		next = now + config.updateSeconds * 1000L;
		hidden = false;
		return shown;
	}

	private static Circle around(double x, double z, double shift, double r, RandomGenerator random) {
		double angle = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * shift;
		return new Circle(x + Math.cos(angle) * d, z + Math.sin(angle) * d, r);
	}

	/** Une zone plus petite, entièrement dans la précédente, qui contient toujours la cible. */
	private Circle inside(double x, double z, double r, RandomGenerator random) {
		for (int i = 0; i < 40; i++) {
			Circle c = around(x, z, r * 0.95, r, random);
			if (Math.hypot(c.x - core.x, c.z - core.z) <= core.r - r) {
				return c;
			}
		}
		double part = (core.r - r) / core.r;
		return new Circle(core.x + (x - core.x) * part, core.z + (z - core.z) * part, r);
	}
}
