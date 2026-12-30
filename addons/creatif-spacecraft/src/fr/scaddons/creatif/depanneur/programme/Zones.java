package fr.scaddons.creatif.depanneur.programme;

import com.spacecraft.script.Ast;
import com.spacecraft.script.CompiledScript;
import com.spacecraft.script.ScriptValue;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Les lignes par lesquelles le programme n'est pas passé, et pourquoi. */
public final class Zones {
	private Zones() {}

	public enum Raison {
		/** Sûr, quel que soit l'état du vaisseau. */
		APRES_SORTIE, TOUJOURS_FAUX,
		/** Vrai pendant cet essai seulement. */
		CONDITION_FAUSSE, AUTRE_BRANCHE, BOUCLE_VIDE, SORTIE_PRISE, APRES_ERREUR;
		public boolean sure() { return ordinal() < 2; }
	}

	/** {@code ligneRaison} : la condition, la sortie ou l'erreur qui explique. */
	public record Zone(int de, int a, Raison raison, int ligneRaison, String condition, List<Suivi.Lue> valeurs) {}

	public static List<Zone> chercher(CompiledScript script, @Nullable Suivi suivi) {
		List<Zone> zones = new ArrayList<>();
		bloc(script.program(), suivi, zones);
		return zones;
	}

	private static void bloc(Ast.Block bloc, @Nullable Suivi suivi, List<Zone> zones) {
		List<Ast.Stmt> liste = bloc.statements();
		for (int i = 0; i < liste.size(); i++) {
			Ast.Stmt s = liste.get(i);
			boolean passee = suivi == null || suivi.passages(s) > 0;
			if (!passee && i == 0) return;
			if (!passee) {
				// Le bloc a commencé puis s'est arrêté avant cette ligne.
				Ast.Stmt avant = liste.get(i - 1);
				boolean erreur = suivi.resultat().error() != null;
				zones.add(new Zone(s.line(), Arbre.derniereLigne(liste.getLast()), erreur ? Raison.APRES_ERREUR : Raison.SORTIE_PRISE, erreur ? suivi.resultat().error().line() : sortie(avant, suivi), "", List.of()));
				return;
			}
			dedans(s, suivi, zones);
			if (s instanceof Ast.Jump && i + 1 < liste.size()) {
				zones.add(new Zone(liste.get(i + 1).line(), Arbre.derniereLigne(liste.getLast()), Raison.APRES_SORTIE, s.line(), "", List.of()));
				return;
			}
		}
	}

	private static void dedans(Ast.Stmt s, @Nullable Suivi suivi, List<Zone> zones) {
		if (s instanceof Ast.If si) {
			int vraie = -1; // première branche prise d'office
			for (int i = 0; i < si.conditions().size() && vraie < 0; i++) {
				Boolean c = constante(si.conditions().get(i));
				if (c != null && c) vraie = i;
				branche(si.blocks().get(i), si.conditions().get(i), c != null && !c, suivi, zones, si);
			}
			for (int i = vraie + 1; vraie >= 0 && i < si.blocks().size(); i++) ajouter(si.blocks().get(i), Raison.TOUJOURS_FAUX, si.conditions().get(vraie), null, zones);
			if (si.otherwise() != null) {
				if (vraie >= 0) ajouter(si.otherwise(), Raison.TOUJOURS_FAUX, si.conditions().get(vraie), null, zones);
				else branche(si.otherwise(), si.conditions().getLast(), false, suivi, zones, si);
			}
			return;
		}
		for (Ast.Block b : Arbre.blocs(s)) {
			Ast.Expr condition = Arbre.expressions(s).getFirst();
			Boolean c = s instanceof Ast.While ? constante(condition) : null;
			if (c != null && !c) ajouter(b, Raison.TOUJOURS_FAUX, condition, null, zones);
			else if (vide(b, suivi)) ajouter(b, echec(suivi, condition) ? Raison.APRES_ERREUR : Raison.BOUCLE_VIDE, condition, suivi, zones);
			else bloc(b, suivi, zones);
		}
	}

	private static void branche(Ast.Block b, Ast.Expr condition, boolean jamais, @Nullable Suivi suivi, List<Zone> zones, Ast.If si) {
		if (jamais) ajouter(b, Raison.TOUJOURS_FAUX, condition, null, zones);
		else if (vide(b, suivi)) {
			boolean autre = b == si.otherwise() || suivi.derniere(condition) == null;
			ajouter(b, echec(suivi, condition) && suivi.actuelle() == si ? Raison.APRES_ERREUR : autre ? Raison.AUTRE_BRANCHE : Raison.CONDITION_FAUSSE, condition, suivi, zones);
		} else bloc(b, suivi, zones);
	}

	private static boolean echec(Suivi suivi, Ast.Expr condition) { return suivi.derniere(condition) == null && suivi.resultat().error() != null; }

	private static boolean vide(Ast.Block b, @Nullable Suivi suivi) {
		return suivi != null && !b.statements().isEmpty() && suivi.passages(b.statements().getFirst()) == 0;
	}

	private static void ajouter(Ast.Block b, Raison raison, Ast.Expr condition, @Nullable Suivi suivi, List<Zone> zones) {
		if (b.statements().isEmpty()) return;
		List<Suivi.Lue> lues = new ArrayList<>();
		if (suivi != null) Arbre.profondeur(condition, e -> {
			ScriptValue v = suivi.derniere(e);
			if (v != null && lues.size() < 6 && (e instanceof Ast.Local || e instanceof Ast.Call || e instanceof Ast.Index)) lues.add(new Suivi.Lue(Arbre.texte(e), Arbre.valeur(v)));
		});
		zones.add(new Zone(b.statements().getFirst().line(), Arbre.derniereLigne(b.statements().getLast()), raison, condition.line(), Arbre.texte(condition), List.copyOf(lues)));
	}

	/** Ligne du return, break ou continue pris dans l'instruction, sinon celle de l'instruction. */
	private static int sortie(Ast.Stmt s, Suivi suivi) {
		int[] ligne = {s.line()};
		for (Ast.Block b : Arbre.blocs(s)) Arbre.instructions(b, x -> { if (x instanceof Ast.Jump && suivi.passages(x) > 0) ligne[0] = x.line(); });
		return ligne[0];
	}

	/** Vrai ou faux écrit en dur ; null si cela dépend du vaisseau. */
	private static @Nullable Boolean constante(Ast.Expr e) {
		return switch (e) {
			case Ast.Literal l -> ScriptValue.truthy(l.value());
			case Ast.Unary u when u.op() == Ast.UnaryOp.NOT -> { Boolean c = constante(u.operand()); yield c == null ? null : !c; }
			case Ast.Logical l -> {
				Boolean g = constante(l.left()), d = constante(l.right());
				yield l.and() ? (g != null && !g || d != null && !d ? Boolean.FALSE : g != null && d != null ? Boolean.TRUE : null)
					: (g != null && g || d != null && d ? Boolean.TRUE : g != null && d != null ? Boolean.FALSE : null);
			}
			default -> null;
		};
	}
}
