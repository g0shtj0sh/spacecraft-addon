package fr.scaddons.creatif.client.depanneur;

import fr.scaddons.creatif.client.depanneur.Dessin.Icone;
import fr.scaddons.creatif.client.depanneur.Dessin.Mot;
import fr.scaddons.creatif.client.depanneur.Dessin.Op;
import fr.scaddons.creatif.client.depanneur.Dessin.Rect;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** L'écran de l'outil, 352 x 214, comme la maquette : trois pannes à la fois. */
public final class EcranMise {
	private EcranMise() {}

	public static final int LARGEUR = 352, HAUTEUR = 214, RANGS = 3;

	public record Rang(String icone, int couleur, String nom, String distance) {}
	public sealed interface Vue {}
	/** Un titre et deux lignes (accueil, cause introuvable, serveur sans Dépanneur). */
	public record Message(String titre, int couleurTitre, String l1, int couleur1, float z1, String l2, float z2) implements Vue {}
	public record Avance(String titre, int pourcent) implements Vue {}
	/** Une famille choisie, une seule panne (ou rien) : grande icône. */
	public record Une(String titre, String icone, int couleur, String texte, String distance) implements Vue {}
	public record Saine(String titre, String dessous) implements Vue {}
	/** Verdict de « Décollage » : grande icône, un ou deux mots. */
	public record Vol(String titre, String icone, int couleur, String verdict, String dessous) implements Vue {}
	public record Liste(String titre, int couleurTitre, List<Rang> rangs, int choisi) implements Vue {}

	public static List<Op> placer(Vue vue, ToIntFunction<String> m) {
		List<Op> o = new ArrayList<>(List.of(new Rect(0, 0, LARGEUR, HAUTEUR, 0xff0d1b21, 0), new Rect(0, 0, LARGEUR, 46, 0xff12303a, 1)));
		switch (vue) {
			case Message v -> {
				mot(o, v.titre, 20, 24, v.couleurTitre, 28, 312, m);
				mot(o, v.l1, 20, 94, v.couleur1, v.z1, 312, m);
				mot(o, v.l2, 20, 138, 0xffdce1e6, v.z2, 312, m);
			}
			case Avance v -> {
				mot(o, v.titre, 20, 24, 0xffc9f6ff, 28, 312, m);
				mot(o, v.pourcent + " %", 20, 100, 0xffdce1e6, 40, 312, m);
				o.add(new Rect(20, 150, 312, 14, 0xff1d4b59, 1));
				o.add(new Rect(20, 150, 312 * Math.clamp(v.pourcent, 0, 100) / 100F, 14, Dessin.CYAN, 2));
			}
			case Une v -> {
				mot(o, v.titre, 20, 24, 0xffc9f6ff, 28, 312, m);
				o.add(new Icone(20, 84, 60, v.icone, v.couleur));
				mot(o, v.texte, 100, 100, 0xffdce1e6, 28, 232, m);
				mot(o, v.distance, 100, 136, 0xff9fb3bd, 26, 232, m);
			}
			case Saine v -> {
				mot(o, v.titre, 20, 24, Dessin.VERT, 28, 312, m);
				o.add(new Icone(LARGEUR / 2F - 50, 74, 100, "ok", Dessin.VERT));
				if (!v.dessous.isEmpty()) mot(o, v.dessous, 20, 186, 0xffdce1e6, 26, 312, m);
			}
			case Vol v -> {
				mot(o, v.titre, 20, 24, 0xffc9f6ff, 28, 312, m);
				o.add(new Icone(20, 84, 72, v.icone, v.couleur));
				mot(o, v.verdict, 112, v.dessous.isEmpty() ? 120 : 100, v.couleur, v.verdict.length() > 9 ? 25 : 30, 226, m);
				mot(o, v.dessous, 112, 140, 0xffdce1e6, 26, 226, m);
			}
			case Liste v -> {
				mot(o, v.titre, 20, 24, v.couleurTitre, 28, 312, m);
				int premiere = Choix.premiereLigne(v.rangs.size(), v.choisi);
				for (int i = 0; i < RANGS && premiere + i < v.rangs.size(); i++) {
					Rang r = v.rangs.get(premiere + i);
					int y = 50 + i * 54;
					boolean ici = premiere + i == v.choisi;
					if (ici) { o.add(new Rect(0, y, LARGEUR, 52, 0xff1d4b59, 1)); o.add(new Rect(0, y, 6, 52, Dessin.CYAN, 2)); }
					o.add(new Icone(14, y + 11, 30, r.icone, r.couleur));
					int couleur = ici ? Dessin.BLANC : 0xff9fb3bd;
					float d = m.applyAsInt(r.distance) * 26 / 8F;
					mot(o, r.nom, 52, y + 27, couleur, 26, LARGEUR - 52 - 12 - d - 8, m);
					if (!r.distance.isEmpty()) mot(o, r.distance, LARGEUR - 12 - d, y + 27, couleur, 26, d + 1, m);
				}
			}
		}
		return o;
	}

	/** {@code y} : milieu de la ligne ; {@code z} : taille de la maquette (8 = police du jeu à l'échelle 1). */
	private static void mot(List<Op> o, String texte, float x, float y, int couleur, float z, float place, ToIntFunction<String> m) {
		if (texte.isEmpty()) return;
		float e = Dessin.reduit(texte, z / 8, place, m);
		o.add(new Mot(x, y - 4 * e, texte, couleur, e, false));
	}
}
