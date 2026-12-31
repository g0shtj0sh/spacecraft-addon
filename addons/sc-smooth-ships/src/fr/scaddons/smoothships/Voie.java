package fr.scaddons.smoothships;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;

/**
 * Deux façons de récrire les couleurs d'un vaisseau qui tourne sous un shader : écrire droit dans le tampon, ou passer par la
 * mémoire de passage du jeu. L'écriture directe est la plus rapide là où nous avons pu mesurer (NVIDIA) ; un autre pilote peut
 * attendre la carte à chaque écriture. On ne devine pas : la première fois qu'un vaisseau tourne sous un shader, de courtes
 * tranches de chaque façon, par paires voisines et en changeant l'ordre, car la vitesse d'un ordinateur varie d'elle-même d'une
 * seconde à l'autre. L'autre façon ne sert que si elle gagne presque toutes ses paires, et nettement.
 */
final class Voie {
	static final int TRANCHE = 24, ECHAUFFEMENT = 4, PAIRES = 6;
	/** En dessous, l'écriture ne pèse rien : pas de quoi comparer. Les couleurs sont récrites par à-coups, pas à chaque image. */
	private static final long SOMMETS = 5_000;
	private static final int TOURNE = 12;
	static final double NET = 0.9;

	private static final double[] durees = new double[TRANCHE];
	private static final double[][] temps = new double[2][PAIRES];
	private static int tranche, images, repos = TOURNE;
	private static boolean copie, juge;
	private static long avant;
	private static String pack = "";
	static String verdict = "not needed yet";

	private Voie() {}

	static void refaire() {
		tranche = images = 0;
		repos = TOURNE;
		copie = juge = false;
		verdict = "not needed yet";
	}

	static boolean parCopie() { return copie; }

	/** Pour les essais : une carte où l'écriture directe attend. */
	static void peutEtreAttendre() {
		if (!SmoothShips.essai("slow-direct")) return;
		long fin = System.nanoTime() + 300_000;
		while (System.nanoTime() < fin) Thread.onSpinWait();
	}

	/** « sommets » : récrits pendant cette image. */
	static void finImage(String qui, long sommets) {
		long t = System.nanoTime();
		double duree = (t - avant) / 1e6;
		avant = t;
		if (!qui.equals(pack)) {
			pack = qui;
			refaire();
		}
		if (juge) return;
		if (SmoothShips.essai("staging") || SmoothShips.essai("direct")) {
			copie = SmoothShips.essai("staging");
			return;
		}
		repos = sommets >= SOMMETS ? 0 : repos + 1;
		if (repos >= TOURNE) { // plus rien ne tourne : cette tranche est à refaire
			images = 0;
			return;
		}
		if (!RenderSystem.getDevice().getDeviceInfo().backendName().equals("OpenGL")) { // Vulkan passe déjà par sa mémoire de passage
			juger(false, "chosen by the game");
			return;
		}
		if (images == 0) copie = passage(tranche);
		if (++images <= ECHAUFFEMENT) return;
		durees[images - ECHAUFFEMENT - 1] = duree;
		if (images < ECHAUFFEMENT + TRANCHE) return;
		temps[copie ? 1 : 0][tranche / 2] = moyenne(durees);
		images = 0;
		if ((++tranche & 1) != 0) return;
		int n = tranche / 2, avis = trancher(temps[0], temps[1], n);
		if (avis == 0) return;
		juger(avis == 2, String.format(java.util.Locale.ROOT, "%s (%.1f ms per frame direct, %.1f staged, %d pairs)", avis == 2 ? "staged" : "direct",
			Arrays.stream(temps[0], 0, n).average().orElse(0), Arrays.stream(temps[1], 0, n).average().orElse(0), n));
		SmoothShips.LOG.info("Colours of turning ships under {}: {}", qui, verdict);
	}

	private static void juger(boolean passage, String dit) {
		copie = passage;
		juge = true;
		verdict = dit;
	}

	/** D P, P D, D P… : une vitesse qui monte ou descend ne favorise personne. */
	static boolean passage(int tranche) { return (tranche & 1) != (tranche >> 1 & 1); }

	/** 0 : encore indécis ; 1 : direct ; 2 : passage, gagnant de toutes ses paires sauf une au plus, et nettement au total. */
	static int trancher(double[] direct, double[] passage, int n) {
		int perdues = 0;
		double d = 0, p = 0;
		for (int i = 0; i < n; i++) {
			if (passage[i] >= direct[i]) perdues++;
			d += direct[i];
			p += passage[i];
		}
		if (perdues > 1) return 1;
		return n < PAIRES ? 0 : p < d * NET ? 2 : 1;
	}

	/** Sans les deux images les plus longues : une saccade du jeu ne décide de rien, un à-coup régulier compte. */
	static double moyenne(double[] t) {
		double[] u = t.clone();
		Arrays.sort(u);
		return Arrays.stream(u, 0, u.length - 2).average().orElse(0);
	}
}
