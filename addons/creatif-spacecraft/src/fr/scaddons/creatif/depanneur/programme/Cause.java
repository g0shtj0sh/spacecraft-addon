package fr.scaddons.creatif.depanneur.programme;

import com.spacecraft.script.Ast;
import com.spacecraft.script.Builtin;
import com.spacecraft.script.ScriptError;
import com.spacecraft.script.ScriptHost;
import com.spacecraft.script.ScriptValue;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * D'où vient la valeur qui a fait échouer le programme : on remonte de la ligne en erreur à celle où elle est née.
 *
 * @param noeud  morceau de programme à corriger (un texte entre guillemets le plus souvent), ou null
 * @param chemin variables traversées, de l'erreur vers la cause
 */
public record Cause(Genre genre, int ligne, List<String> args, Ast.@Nullable Expr noeud, ScriptValue.@Nullable Ref bloc, List<Passage> chemin) {
	public enum Genre {
		BLOC_INTROUVABLE, BLOC_DISPARU, GROUPE_VIDE, TYPE_ABSENT, PROPRIETE_INCONNUE, PROPRIETE_VAISSEAU_INCONNUE, ACTION_INCONNUE, COULEUR_INCONNUE,
		INDICE_HORS_LISTE, TEXTE_PAS_NOMBRE, SANS_RESULTAT, NIL_ECRIT, GARDEE, VALEUR
	}

	public record Passage(String variable, int ligne) {}

	public static @Nullable Cause chercher(Suivi suivi, ScriptHost hote) {
		ScriptError erreur = suivi.resultat().error();
		if (erreur == null || erreur.kind() != ScriptError.Kind.RUNTIME || suivi.actuelle() == null) return null;
		Ast.Expr fautive = fautive(suivi, erreur);
		if (fautive == null) return null;
		if (fautive instanceof Ast.Call c && erreur.key().equals(ScriptError.UNKNOWN_ACTION)) {
			int i = c.function() == Builtin.ACT ? 1 : 0;
			return new Cause(Genre.ACTION_INCONNUE, c.line(), erreur.args(), c.args().get(i), i == 1 && suivi.derniere(c.args().getFirst()) instanceof ScriptValue.Ref r ? r : null, List.of());
		}
		if (fautive instanceof Ast.Call c && erreur.key().equals(ScriptError.UNKNOWN_COLOR))
			return new Cause(Genre.COULEUR_INCONNUE, c.line(), erreur.args(), c.args().get(1), null, List.of());
		Ast.Expr suspecte = suspecte(suivi, erreur, fautive);
		return suspecte == null ? null : remonter(suivi, hote, suspecte);
	}

	/** L'expression en cours de calcul quand l'erreur est partie : la plus profonde dont tout est connu sauf elle. */
	private static Ast.@Nullable Expr fautive(Suivi suivi, ScriptError erreur) {
		Ast.Expr[] trouvee = {null};
		for (Ast.Expr racine : Arbre.expressions(suivi.actuelle())) Arbre.profondeur(racine, e -> {
			if (trouvee[0] == null && !suivi.vueDansLePas(e) && e.line() == erreur.line() && e.column() == erreur.column()
				&& Arbre.enfants(e).stream().allMatch(suivi::vueDansLePas)) trouvee[0] = e;
		});
		if (trouvee[0] == null) for (Ast.Expr racine : Arbre.expressions(suivi.actuelle()))
			if (racine.line() == erreur.line() && racine.column() == erreur.column()) trouvee[0] = racine;
		return trouvee[0];
	}

	private static Ast.@Nullable Expr suspecte(Suivi suivi, ScriptError erreur, Ast.Expr fautive) {
		if (suivi.vueDansLePas(fautive)) return fautive;
		if (fautive instanceof Ast.Call c && erreur.key().equals(ScriptError.BAD_ARGUMENT) && erreur.args().size() > 1) {
			try {
				int i = Integer.parseInt(erreur.args().get(1)) - 1;
				if (i >= 0 && i < c.args().size()) return c.args().get(i);
			} catch (NumberFormatException e) { return null; }
		}
		if (fautive instanceof Ast.Index i) return erreur.key().equals(ScriptError.BAD_INDEX) ? i.index() : i.target();
		if (fautive instanceof Ast.Binary b && erreur.key().equals(ScriptError.DIVISION_BY_ZERO)) return b.right();
		List<Ast.Expr> enfants = Arbre.enfants(fautive);
		for (Ast.Expr e : enfants) if (suivi.derniere(e) instanceof ScriptValue.Nil) return e;
		if (fautive instanceof Ast.Binary) for (Ast.Expr e : enfants) if (!(suivi.derniere(e) instanceof ScriptValue.Num)) return e;
		return enfants.isEmpty() ? null : enfants.getFirst();
	}

	static Cause remonter(Suivi suivi, ScriptHost hote, Ast.Expr depart) {
		List<Passage> chemin = new ArrayList<>();
		Ast.Expr e = depart;
		for (int garde = 0; garde < 32; garde++) {
			ScriptValue valeur = suivi.derniere(e);
			switch (e) {
				case Ast.Local l -> {
					Suivi.Rangement r = suivi.rangement(l.slot());
					if (r == null) return simple(Genre.VALEUR, l, chemin, l.name(), texte(valeur));
					chemin.add(new Passage(l.name(), r.instruction().line()));
					if (r.valeur() == null) return new Cause(Genre.GARDEE, r.instruction().line(), List.of(l.name(), texte(valeur)), null, null, List.copyOf(chemin));
					if (r.instruction() instanceof Ast.EachFor || r.instruction() instanceof Ast.NumericFor)
						return new Cause(Genre.VALEUR, r.instruction().line(), List.of(l.name(), texte(valeur)), null, null, List.copyOf(chemin));
					e = r.valeur();
					continue;
				}
				case Ast.Logical l -> {
					ScriptValue gauche = suivi.derniere(l.left());
					e = gauche != null && ScriptValue.truthy(gauche) == l.and() ? l.right() : l.left();
					continue;
				}
				case Ast.Literal l -> { return simple(l.value() instanceof ScriptValue.Nil ? Genre.NIL_ECRIT : Genre.VALEUR, l, chemin, Arbre.texte(l), texte(l.value())); }
				case Ast.Index i -> {
					if (!(valeur instanceof ScriptValue.Nil)) return simple(Genre.VALEUR, i, chemin, Arbre.texte(i), texte(valeur));
					ScriptValue cible = suivi.derniere(i.target());
					if (cible instanceof ScriptValue.ListValue liste && liste.items().isEmpty()) {
						Cause vide = remonter(suivi, hote, i.target());
						if (vide.genre == Genre.GROUPE_VIDE || vide.genre == Genre.TYPE_ABSENT) return new Cause(vide.genre, vide.ligne, vide.args, vide.noeud, null, joindre(chemin, vide.chemin));
					}
					int taille = cible instanceof ScriptValue.ListValue l ? l.items().size() : cible instanceof ScriptValue.Str s ? s.value().length() : 0;
					return simple(Genre.INDICE_HORS_LISTE, i, chemin, texte(suivi.derniere(i.index())), String.valueOf(taille));
				}
				case Ast.Call c -> { return appel(suivi, hote, c, valeur, chemin); }
				default -> { return simple(Genre.VALEUR, e, chemin, Arbre.texte(e), texte(valeur)); }
			}
		}
		return simple(Genre.VALEUR, e, chemin, Arbre.texte(e), texte(suivi.derniere(e)));
	}

	private static Cause appel(Suivi suivi, ScriptHost hote, Ast.Call c, @Nullable ScriptValue valeur, List<Passage> chemin) {
		boolean nil = valeur instanceof ScriptValue.Nil;
		Ast.Expr premier = c.args().isEmpty() ? null : c.args().getFirst();
		String a = premier == null ? "" : brut(suivi.derniere(premier));
		return switch (c.function()) {
			case BLOCK -> nil ? new Cause(Genre.BLOC_INTROUVABLE, c.line(), List.of(a), origine(suivi, premier), null, List.copyOf(chemin)) : simple(Genre.VALEUR, c, chemin, Arbre.texte(c), texte(valeur));
			case GROUP, BLOCKS -> valeur instanceof ScriptValue.ListValue l && l.items().isEmpty()
				? new Cause(c.function() == Builtin.GROUP ? Genre.GROUPE_VIDE : Genre.TYPE_ABSENT, c.line(), List.of(a), origine(suivi, premier), null, List.copyOf(chemin))
				: simple(Genre.VALEUR, c, chemin, Arbre.texte(c), texte(valeur));
			case GET -> {
				ScriptValue.Ref bloc = suivi.derniere(premier) instanceof ScriptValue.Ref r ? r : null;
				if (!nil || bloc == null) yield simple(Genre.VALEUR, c, chemin, Arbre.texte(c), texte(valeur));
				if (!hote.exists(bloc)) yield new Cause(Genre.BLOC_DISPARU, c.line(), List.of(bloc.label()), null, bloc, List.copyOf(chemin));
				yield new Cause(Genre.PROPRIETE_INCONNUE, c.line(), List.of(brut(suivi.derniere(c.args().get(1))), bloc.label()), origine(suivi, c.args().get(1)), bloc, List.copyOf(chemin));
			}
			case GRID -> nil ? new Cause(Genre.PROPRIETE_VAISSEAU_INCONNUE, c.line(), List.of(a), origine(suivi, premier), null, List.copyOf(chemin)) : simple(Genre.VALEUR, c, chemin, Arbre.texte(c), texte(valeur));
			case NUM -> nil ? simple(Genre.TEXTE_PAS_NOMBRE, c, chemin, a) : simple(Genre.VALEUR, c, chemin, Arbre.texte(c), texte(valeur));
			case ECHO, WRITE, BAR, COLOR, SIZE, CLEAR -> simple(Genre.SANS_RESULTAT, c, chemin, c.function().id());
			default -> simple(Genre.VALEUR, c, chemin, Arbre.texte(c), texte(valeur));
		};
	}

	/** Le texte entre guillemets d'où vient ce nom, à travers les variables ; null s'il est calculé. */
	private static Ast.@Nullable Expr origine(Suivi suivi, Ast.@Nullable Expr e) {
		for (int garde = 0; garde < 8 && e != null; garde++) {
			if (e instanceof Ast.Literal l) return l.value() instanceof ScriptValue.Str ? l : null;
			Suivi.Rangement r = e instanceof Ast.Local v ? suivi.rangement(v.slot()) : null;
			e = r == null || r.instruction() instanceof Ast.EachFor || r.instruction() instanceof Ast.NumericFor ? null : r.valeur();
		}
		return null;
	}

	/** Pièges muets : lecture d'une propriété qui n'existe pas, ordre sans effet, groupe vide. Un par endroit du programme. */
	public static List<Cause> muettes(Suivi suivi, ScriptHost hote) {
		List<Cause> liste = new ArrayList<>();
		for (var v : suivi.valeurs()) if (v.getKey() instanceof Ast.Call c) {
			boolean vide = v.getValue() instanceof ScriptValue.ListValue l && l.items().isEmpty(), nil = v.getValue() instanceof ScriptValue.Nil;
			if (switch (c.function()) { case BLOCK, GET, GRID -> nil; case GROUP, BLOCKS -> vide; default -> false; }) liste.add(appel(suivi, hote, c, v.getValue(), List.of()));
		}
		liste.sort(java.util.Comparator.comparingInt(Cause::ligne));
		return liste;
	}

	private static Cause simple(Genre genre, Ast.Expr e, List<Passage> chemin, String... args) { return new Cause(genre, e.line(), List.of(args), null, null, List.copyOf(chemin)); }
	private static String texte(@Nullable ScriptValue v) { return v == null ? "?" : Arbre.valeur(v); }
	private static String brut(@Nullable ScriptValue v) { return v instanceof ScriptValue.Str s ? s.value() : texte(v); }
	private static List<Passage> joindre(List<Passage> a, List<Passage> b) { List<Passage> l = new ArrayList<>(a); l.addAll(b); return List.copyOf(l); }
}
