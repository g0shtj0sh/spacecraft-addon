package fr.scaddons.creatif.client.depanneur;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Les décisions de l'affichage, sans rien du jeu : quelle panne montrer, rapport périmé, tailles, étiquette, rapport à copier. */
public final class Choix {
	private Choix() {}

	/** Ce qu'il faut d'une panne pour la suivre d'un rapport à l'autre. */
	public record P(String cle, String sujet, int grille, boolean note) {}
	/** {@code repare} : la panne a disparu et rien ne suit sur le même sujet. {@code index} : dans la liste du serveur, -1 si aucune. */
	public record Suite(boolean repare, int index) {}

	/** Numéros (ceux du serveur) des pannes montrées : les remarques seulement quand une famille est choisie, ou demandées. */
	public static List<Integer> visibles(List<P> pannes, int famille, boolean remarques) {
		List<Integer> v = new ArrayList<>();
		for (int i = 0; i < pannes.size(); i++) if (famille >= 0 || remarques || !pannes.get(i).note) v.add(i);
		return v;
	}

	public static int tourner(List<Integer> v, int choisie, int sens) {
		if (v.isEmpty()) return -1;
		int r = v.indexOf(choisie);
		return v.get(r < 0 ? 0 : Math.floorMod(r + sens, v.size()));
	}

	/** Nouvelle vérification demandée par le joueur : la même panne si elle est toujours là, sinon la première. */
	public static int garder(List<P> pannes, List<Integer> v, String cle) {
		for (int i : v) if (pannes.get(i).cle.equals(cle)) return i;
		return v.isEmpty() ? -1 : v.getFirst();
	}

	/** Après une réparation : toujours là = la même ; disparue = la suivante du même sujet, sinon « réparé ». */
	public static Suite apresReparation(List<P> pannes, List<Integer> v, P ancienne) {
		for (int i : v) if (pannes.get(i).cle.equals(ancienne.cle)) return new Suite(false, i);
		for (int i : v) if (pannes.get(i).sujet.equals(ancienne.sujet) && pannes.get(i).grille == ancienne.grille) return new Suite(false, i);
		return new Suite(true, v.isEmpty() ? -1 : v.getFirst());
	}

	/** Après « Annuler » : la panne revenue, sinon celle qu'on regardait. */
	public static int apresAnnulation(List<P> pannes, List<Integer> v, Set<String> avant, String cle) {
		for (int i : v) if (!avant.contains(pannes.get(i).cle)) return i;
		return garder(pannes, v, cle);
	}

	public static boolean perime(int connue, int recue) { return recue < connue; }

	/** Première des trois lignes de l'écran : la choisie reste visible. */
	public static int premiereLigne(int n, int choisi) { return Math.clamp(choisi - 1, 0, Math.max(0, n - EcranMise.RANGS)); }

	/** Notre pixel d'interface en pixels réels : celui du jeu, sans dépasser la hauteur de fenêtre / 360 (maquette). */
	public static double unite(double jeu, int hauteur) {
		return Math.max(Math.min(jeu, hauteur < 600 ? 1.5 : 2), Math.min(jeu, Math.floor(hauteur / 360.0)));
	}

	/** Coin haut gauche de l'étiquette, et si la cible est hors de l'écran (flèche). */
	public record Place(float x, float y, boolean loin, boolean gauche) {}

	/**
	 * {@code nx}, {@code ny} : la cible projetée (-1 à 1, y vers le haut). {@code droite} : bord gauche de la carte, ou la largeur de l'écran.
	 * {@code k} : notre unité en unités du jeu.
	 */
	public static Place etiquette(float nx, float ny, boolean derriere, float largeur, float hauteur, float ecranL, float ecranH, float droite, float k) {
		if (derriere) { nx = -nx; ny = -1; }
		boolean loin = derriere || Math.abs(nx) > .93F || Math.abs(ny) > .86F;
		float l = largeur / 2 + 4 * k;
		float x = Math.max(l, Math.min(droite - l, (nx + 1) * ecranL / 2)), y = Math.max(hauteur * 1.6F, Math.min(ecranH - 60 * k, (1 - ny) * ecranH / 2));
		return new Place(Math.round(x - largeur / 2), Math.round(y - (loin ? .5F : 1.35F) * hauteur), loin, nx < 0);
	}

	/** Retire ce qu'un joueur a pu nommer (entre guillemets). */
	public static String anonyme(String s) { return s.replaceAll("«[^»]*»", "« … »").replaceAll("“[^”]*”", "“…”").replaceAll("\"[^\"]*\"", "\"…\""); }

	public static String rapport(List<String> lignes) { return String.join("\n", lignes.stream().map(Choix::anonyme).toList()); }
}
