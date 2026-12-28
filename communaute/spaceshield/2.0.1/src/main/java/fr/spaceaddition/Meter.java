package fr.spaceaddition;

import java.util.Map;
import java.util.TreeMap;
import org.slf4j.LoggerFactory;

/** Chronomètre pour les essais, activé par {@code -Dspaceaddons.mesure=true} ; sinon il ne coûte rien. */
public final class Meter {
	public static final boolean ON = Boolean.getBoolean("spaceaddons.mesure");
	private static final Map<String, long[]> TIMES = new TreeMap<>();

	private Meter() {
	}

	public static long start() {
		return ON ? System.nanoTime() : 0L;
	}

	public static void stop(String name, long start) {
		if (ON) {
			long spent = System.nanoTime() - start;
			synchronized (TIMES) {
				long[] sum = TIMES.computeIfAbsent(name, n -> new long[2]);
				sum[0] += spent;
				sum[1]++;
			}
		}
	}

	/** Écrit le temps moyen de chaque mesure depuis le dernier relevé. */
	public static void report(String title) {
		synchronized (TIMES) {
			StringBuilder text = new StringBuilder();
			TIMES.forEach((name, sum) -> text.append(String.format(java.util.Locale.ROOT, " %s %.1f us (%d fois)", name, sum[0] / 1000.0 / sum[1], sum[1])));
			LoggerFactory.getLogger("mesure").info("MESURE {} :{}", title, text);
			TIMES.clear();
		}
	}
}
