package fr.scaddons.creatif.client.depanneur;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/** Ce qu'un affichage dessine, sans rien du jeu : des rectangles, des mots et des icônes 9x9. Sert à la carte comme à l'écran de l'outil. */
public final class Dessin {
	private Dessin() {}

	public sealed interface Op permits Rect, Mot, Icone {}
	/** {@code couche} : ordre d'empilement (l'écran de l'outil s'en sert pour ne jamais mettre deux surfaces au même plan). */
	public record Rect(float x, float y, float l, float h, int argb, int couche) implements Op {}
	public record Mot(float x, float y, String texte, int argb, float echelle, boolean ombre) implements Op {}
	public record Icone(float x, float y, float taille, String nom, int argb) implements Op {}

	public static final int TEXTE = 0xffe3e8ec, GRIS = 0xffa3adb6, BLANC = 0xffffffff, CYAN = 0xff58cfe6, VERT = 0xff7bcb6a,
		ROUGE = 0xffef6a52, ORANGE = 0xfff0a030, ETEINT = 0xff9aa4ae, FOND_ETIQUETTE = 0xb80b0e12;

	public static final Map<String, String[]> ICONES = Map.ofEntries(
		i("air", ".111.....", "...1.111.", "1111...1.", ".......1.", "11111111.", ".........", "1111111..", "......1..", "....11..."),
		i("elec", ".....11..", "....11...", "...11....", "..11111..", "....11...", "...11....", "..11.....", ".11......", "........."),
		i("h2", ".........", "11.....11", "11.....11", "111111111", "111111111", "11.....11", "11.....11", ".........", "........."),
		i("pouss", "..11111..", "..11111..", "...111...", "..11111..", "..22222..", "..22222..", "...222...", "...222...", "....2...."),
		i("assem", "1111.....", "1..1.....", "1..11111.", "1111...1.", "...1...1.", "...11111.", ".........", ".........", "........."),
		i("mach", "...1.1...", ".1.111.1.", "..11111..", "1111.1111", ".11...11.", "1111.1111", "..11111..", ".1.111.1.", "...1.1..."),
		i("cmd", "..11111..", ".1..1..1.", "1...1...1", "1...1...1", "1...111.1", "1.......1", "1.......1", ".1.....1.", "..11111.."),
		i("prog", ".........", "1........", ".1.......", "..1......", ".1.......", "1........", "....1111.", ".........", "........."),
		i("def", "....1....", "..11111..", ".1..1..1.", ".1..1..1.", "111111111", ".1..1..1.", ".1..1..1.", "..11111..", "....1...."),
		i("plan", "111111111", "1...1...1", "1...1...1", "1...11111", "11111...1", "1...1...1", "1...1...1", "1...1...1", "111111111"),
		i("droit", "..11111..", ".1.....1.", ".1.....1.", "111111111", "1.......1", "1...1...1", "1...1...1", "1.......1", "111111111"),
		i("perf", ".........", "......11.", "......11.", "...11.11.", "...11.11.", "11.11.11.", "11.11.11.", "11.11.11.", "........."),
		i("ok", ".........", ".......11", "......111", ".....111.", "11..111..", "111111...", ".1111....", "..11.....", "........."),
		i("q", "..11111..", ".11...11.", "......11.", ".....11..", "....11...", "....11...", ".........", "....11...", "....11..."),
		i("vol", "....1....", "...111...", "..11111..", ".1.111.1.", "...111...", "...111...", ".........", "111111111", "........."),
		i("non", ".........", ".11...11.", "..11.11..", "...111...", "...111...", "..11.11..", ".11...11.", ".........", "........."),
		i("mais", "....1....", "....1....", "...111...", "...1.1...", "..11.11..", "..11.11..", ".1111111.", ".111.111.", "111111111"));

	private static Map.Entry<String, String[]> i(String nom, String... l) { return Map.entry(nom, l); }

	/** Retour à la ligne aux espaces ; un mot plus large que la place est coupé. */
	public static List<String> couper(String texte, int largeur, ToIntFunction<String> mesure) {
		List<String> lignes = new ArrayList<>();
		for (String bloc : texte.split("\n", -1)) {
			String ligne = "";
			for (String mot : bloc.split(" ", -1)) {
				String essai = ligne.isEmpty() ? mot : ligne + " " + mot;
				if (mesure.applyAsInt(essai) <= largeur) { ligne = essai; continue; }
				if (!ligne.isEmpty()) lignes.add(ligne);
				ligne = mot;
				while (ligne.length() > 1 && mesure.applyAsInt(ligne) > largeur) {
					int n = ligne.length() - 1;
					while (n > 1 && mesure.applyAsInt(ligne.substring(0, n)) > largeur) n--;
					lignes.add(ligne.substring(0, n)); ligne = ligne.substring(n);
				}
			}
			lignes.add(ligne);
		}
		return lignes;
	}

	/** Mot réduit s'il le faut pour tenir dans {@code place}. */
	public static float reduit(String texte, float echelle, float place, ToIntFunction<String> mesure) {
		int l = mesure.applyAsInt(texte);
		return l * echelle <= place || l == 0 ? echelle : place / l;
	}
}
