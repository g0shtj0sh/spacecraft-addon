package fr.scaddons.smoothships;

import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Le mod ne doit jamais ralentir le jeu. Si le temps passé chez nous paraît trop long à côté de celui que SpaceCraft mettrait, le
 * jeu tranche : une seconde avec nous, une sans, une avec, en vrai temps d'image. Nettement plus rapide sans, le mod se retire.
 * Une seule fois par monde et par pack de shaders.
 */
final class Balance {
	private static final long SECONDE = 1_000_000_000L;
	/** En dessous d'une milliseconde par image, il n'y a rien à gagner à chercher. */
	private static final double LOURD = 1e6;
	private static final int FENETRE = 300, ECHAUFFEMENT = 8;
	private static final double NET = 0.9;

	/** 0 : on observe ; 1, 2, 3 : avec, sans, avec. */
	private static int etape;
	private static final double[] moyennes = new double[4], vues = new double[4];
	private static int images, lourdes, comptees;
	private static long avant, debut, somme, faces;
	private static String juge = "";
	private static ClientLevel monde;

	private Balance() {}

	/** Vrai pendant la seconde sans nous. */
	static boolean coupe() { return etape == 2; }

	static void reessayer() {
		juge = "";
		etape = 0;
		images = lourdes = 0;
	}

	/** Rend la raison de se retirer, ou null. */
	static RuntimeException finImage(String qui, ClientLevel ici, long chezNous, int presentees) {
		long t = System.nanoTime(), duree = t - avant;
		avant = t;
		if (ici != monde || etape != 0 && !qui.equals(juge)) {
			monde = ici;
			reessayer();
			return null;
		}
		if (qui.isEmpty() || ici == null) return null;
		if (etape == 0) {
			if (qui.equals(juge) || presentees == 0) return null;
			images++;
			if (chezNous > LOURD && chezNous > presentees * Memoire.parFace / 2 || SmoothShips.essai("slow")) lourdes++;
			if (images < FENETRE) return null;
			boolean suspect = lourdes > FENETRE * 0.9;
			images = lourdes = 0;
			if (suspect) {
				juge = qui;
				SmoothShips.LOG.info("Smooth ships look heavy on this computer ({} ms per frame): comparing with SpaceCraft's own rendering", chezNous / 1e6);
				commencer(1, t);
			}
			return null;
		}
		if (++images <= ECHAUFFEMENT) {
			debut = t;
			return null;
		}
		somme += duree;
		comptees++;
		faces += presentees;
		if (t - debut < SECONDE) return null;
		moyennes[etape] = somme / 1e6 / comptees;
		vues[etape] = (double) faces / comptees;
		if (etape < 3) {
			commencer(etape + 1, t);
			return null;
		}
		etape = images = 0;
		if (Math.abs(vues[2] / vues[1] - 1) > 0.1 || Math.abs(vues[3] / vues[1] - 1) > 0.1) { // le joueur a bougé : rien à en tirer
			juge = "";
			return null;
		}
		double avec = Math.min(moyennes[1], moyennes[3]), sans = moyennes[2];
		boolean retrait = trancher(avec, sans);
		String chiffres = String.format(java.util.Locale.ROOT, "%.1f ms per frame with it, %.1f without", avec, sans);
		SmoothShips.LOG.info("Smooth ships compared: {}, {}", chiffres, retrait ? "SpaceCraft is faster here" : "kept");
		return retrait ? new IllegalStateException("slower than SpaceCraft on this computer (" + chiffres + ")") : null;
	}

	static boolean trancher(double avec, double sans) { return sans < avec * NET; }

	private static void commencer(int e, long t) {
		etape = e;
		debut = t;
		somme = faces = 0;
		images = comptees = 0;
	}
}
