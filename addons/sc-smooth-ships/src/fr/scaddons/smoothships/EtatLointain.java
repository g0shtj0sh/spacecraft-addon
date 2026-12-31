package fr.scaddons.smoothships;

import net.fabricmc.loader.api.FabricLoader;

/** Où en est le dessin du terrain lointain, lisible même sans Distant Horizons. */
public final class EtatLointain {
	/** La version de Distant Horizons dont le dessin a été lu et comparé : avec une autre, on ne touche à rien. */
	public static final String VERSION = "3.5.0";
	static volatile boolean panne;
	static int passes;
	/** Premières passes où l'on demande à la carte graphique si elle a refusé quelque chose (la question coûte trop pour la poser toujours). */
	static int aControler = 12;
	/** Par passe : morceaux, morceaux sans rien à dessiner, dessins. */
	static final int[][] comptes = new int[8][3];

	private EtatLointain() {}

	/** Distant Horizons est là, dans la version attendue. */
	public static boolean possible() { return version().split("[-+]")[0].equals(VERSION); }

	private static String version() {
		return FabricLoader.getInstance().getModContainer("distanthorizons").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("none");
	}

	/** Le joueur change le réglage ; rallumer efface la panne. */
	static void regler(boolean oui) {
		Reglages.lointain = oui;
		if (oui) { panne = false; aControler = 12; }
	}

	static String rapport() {
		String v = version();
		return v + (v.equals("none") ? "" : !possible() ? ", left alone (made for " + VERSION + ")" : !Reglages.lointain ? ", far terrain: off" : panne ? ", far terrain: stopped after an error"
			: passes == 0 ? ", far terrain: not drawn by this mod yet" : Packs.actif() ? ", far terrain: left alone with shaders" : ", far terrain: on");
	}

	static void compter(int passe, int morceaux, int vides, int dessins) {
		int[] c = comptes[passe & 7];
		c[0] = morceaux;
		c[1] = vides;
		c[2] = dessins;
		passes++;
	}
}
