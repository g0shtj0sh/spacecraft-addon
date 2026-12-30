package fr.scaddons.creatif.depanneur.programme;

import com.spacecraft.script.Ast;
import com.spacecraft.script.Builtin;
import com.spacecraft.script.ScreenPage;
import com.spacecraft.script.ScriptCompiler;
import com.spacecraft.script.ScriptError;
import com.spacecraft.script.ScriptHost;
import com.spacecraft.script.ScriptLimits;
import com.spacecraft.script.ScriptValue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Une ligne à remplacer, déjà essayée à blanc. {@code reste} : l'erreur suivante, null si le programme va au bout.
 */
public record Correction(int ligne, String avant, String apres, String source, @Nullable ScriptError reste) {
	public boolean suffit() { return reste == null; }

	/** Ce que le programme peut nommer sur ce vaisseau, limité à ce que son propriétaire a le droit de voir. */
	public interface Lexique {
		Collection<String> blocs();
		Collection<String> groupes();
		Collection<String> types();
		Collection<String> proprietes(ScriptValue.Ref bloc);
		Collection<String> proprietesVaisseau();
		Collection<String> actions(ScriptValue.@Nullable Ref bloc);
	}

	/** Remplacements possibles, au plus trois, pas encore essayés. {@code tourne} : le programme va au bout, un nom absent est peut-être voulu. */
	public static List<String> candidats(String source, @Nullable Cause cause, @Nullable ScriptError compilation, Lexique mots, boolean tourne) {
		List<String> sources = new ArrayList<>();
		if (compilation != null) {
			String nom = compilation.args().isEmpty() ? "" : compilation.args().getFirst();
			Collection<String> connus = switch (compilation.key()) {
				case ScriptError.UNKNOWN_FUNCTION -> Arrays.stream(Builtin.values()).map(Builtin::id).toList();
				case ScriptError.UNDECLARED -> declarees(source, compilation.line());
				default -> List.of();
			};
			for (String autre : Noms.proches(nom, connus, 3)) ajouter(sources, remplacer(source, compilation.line(), compilation.column(), nom, autre));
			return sources;
		}
		if (cause == null || !(cause.noeud() instanceof Ast.Literal l) || !(l.value() instanceof ScriptValue.Str texte)) return sources;
		Collection<String> connus = switch (cause.genre()) {
			case BLOC_INTROUVABLE -> mots.blocs();
			case GROUPE_VIDE -> mots.groupes();
			case TYPE_ABSENT -> mots.types();
			case PROPRIETE_INCONNUE -> cause.bloc() == null ? List.of() : mots.proprietes(cause.bloc());
			case PROPRIETE_VAISSEAU_INCONNUE -> mots.proprietesVaisseau();
			case ACTION_INCONNUE -> mots.actions(cause.bloc());
			case COULEUR_INCONNUE -> Arrays.stream(ScreenPage.Color.values()).map(ScreenPage.Color::id).toList();
			default -> List.of();
		};
		// Il tourne : seulement le même nom mal écrit, jamais un voisin qui lui ressemble. En erreur, il ne marche déjà plus : le joueur choisit sur l'avant et l'après.
		boolean nomDeJoueur = tourne && (cause.genre() == Cause.Genre.BLOC_INTROUVABLE || cause.genre() == Cause.Genre.GROUPE_VIDE);
		for (String autre : nomDeJoueur ? Noms.surs(texte.value(), connus, 3) : Noms.proches(texte.value(), connus, 3)) ajouter(sources, remplacerTexte(source, l.line(), l.column(), autre));
		return sources;
	}

	/** Essaie un remplacement à blanc ; null s'il ne change rien à l'erreur de départ. */
	public static @Nullable Correction essayer(String avant, String apres, ScriptError depart, ScriptHost hote, ScriptLimits limites, String argument, Map<String, ScriptValue> gardees) {
		int ligne = 0;
		String[] a = avant.split("\n", -1), b = apres.split("\n", -1);
		while (ligne < a.length - 1 && a[ligne].equals(b[ligne])) ligne++;
		ScriptError reste;
		try {
			reste = Suivi.essayer(ScriptCompiler.compile(apres, limites), hote, limites, argument, gardees).resultat().error();
		} catch (ScriptError e) {
			reste = e;
		}
		if (reste != null && reste.key().equals(depart.key()) && reste.line() == depart.line() && reste.column() <= depart.column()) return null;
		return new Correction(ligne + 1, a[ligne].strip(), b[ligne].strip(), apres, reste);
	}

	private static void ajouter(List<String> sources, @Nullable String source) { if (source != null) sources.add(source); }

	private static int debut(String source, int ligne, int colonne) {
		int i = 0;
		for (int l = 1; l < ligne; l++) { i = source.indexOf('\n', i) + 1; if (i == 0) return -1; }
		return i + colonne - 1 < source.length() && colonne > 0 ? i + colonne - 1 : -1;
	}

	static @Nullable String remplacer(String source, int ligne, int colonne, String nom, String autre) {
		int d = debut(source, ligne, colonne);
		return d < 0 || nom.isEmpty() || !source.startsWith(nom, d) ? null : source.substring(0, d) + autre + source.substring(d + nom.length());
	}

	static @Nullable String remplacerTexte(String source, int ligne, int colonne, String autre) {
		int d = debut(source, ligne, colonne);
		if (d < 0) return null;
		char g = source.charAt(d);
		if (g != '"' && g != '\'') return null;
		int f = d + 1;
		while (f < source.length() && source.charAt(f) != g && source.charAt(f) != '\n') f += source.charAt(f) == '\\' ? 2 : 1;
		if (f >= source.length() || source.charAt(f) != g) return null;
		return source.substring(0, d + 1) + autre.replace("\\", "\\\\").replace(String.valueOf(g), "\\" + g) + source.substring(f);
	}

	private static final Pattern DECLARE = Pattern.compile("\\b(?:var|for)\\s+([A-Za-z_][A-Za-z0-9_]*)");
	private static List<String> declarees(String source, int jusque) {
		List<String> noms = new ArrayList<>();
		String[] lignes = source.split("\n", -1);
		for (int i = 0; i < Math.min(jusque, lignes.length); i++) for (Matcher m = DECLARE.matcher(lignes[i]); m.find();) noms.add(m.group(1));
		return noms;
	}
}
