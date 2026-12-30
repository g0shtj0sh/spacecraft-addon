package fr.scaddons.creatif.depanneur.programme;

import com.spacecraft.script.Ast;
import com.spacecraft.script.CompiledScript;
import com.spacecraft.script.Interpreter;
import com.spacecraft.script.RunResult;
import com.spacecraft.script.ScriptHost;
import com.spacecraft.script.ScriptLimits;
import com.spacecraft.script.ScriptValue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Un essai à blanc d'un programme, suivi pas à pas. L'interpréteur de SpaceCraft met les actions de côté : tant qu'on ne les
 * applique pas, rien ne bouge. Thread du serveur seulement.
 */
public final class Suivi {
	public static final int PAS_MAX = 2_000, LUES_MAX = 12;
	private static @Nullable Suivi courant;

	/** Une valeur vue sur un pas. Son texte n'est écrit que si on le demande : un essai en voit passer des milliers. */
	public static final class Lue {
		private final String texte;
		private final @Nullable ScriptValue brute;
		private @Nullable String valeur;
		public Lue(String texte, String valeur) { this.texte = texte; this.brute = null; this.valeur = valeur; }
		Lue(String texte, ScriptValue brute) { this.texte = texte; this.brute = brute; }
		public String texte() { return texte; }
		public String valeur() { return valeur == null ? valeur = Arbre.valeur(brute) : valeur; }
		@Override public String toString() { return "Lue[texte=" + texte + ", valeur=" + valeur() + "]"; }
		private boolean pareille(Lue l) { return texte.equals(l.texte) && (brute == l.brute || valeur().equals(l.valeur())); }
	}

	/** Une instruction passée (ou une boucle qui se redemande si elle continue). */
	public static final class Pas {
		public final Ast.Stmt instruction;
		public final List<Lue> lues = new ArrayList<>(4);
		Pas(Ast.Stmt instruction) { this.instruction = instruction; }
		public int ligne() { return instruction.line(); }
	}

	/** Dernière chose rangée dans une variable ; {@code valeur} nulle : gardée d'un lancement précédent. */
	record Rangement(Ast.Stmt instruction, Ast.@Nullable Expr valeur) {}

	/** Tout ce qu'on sait d'une expression, préparé avant l'essai : une seule recherche à chaque valeur. */
	private static final class Noeud {
		final Ast.Stmt proprietaire;
		final Ast.Expr expression;
		final boolean utile;
		final int case_;
		final @Nullable Rangement rangement;
		@Nullable String texte;
		@Nullable ScriptValue derniere;
		int pas = -1;
		Noeud(Ast.Stmt s, Ast.Expr e, boolean racine) {
			proprietaire = s; expression = e;
			utile = !(e instanceof Ast.Literal || e instanceof Ast.Call c && c.function().id().equals("echo"))
				&& (racine || e instanceof Ast.Local || e instanceof Ast.Call || e instanceof Ast.Index);
			case_ = switch (s) {
				case Ast.VarDecl d when d.value() == e -> d.slot();
				case Ast.PersistDecl d when d.value() == e -> d.slot();
				case Ast.Assign d when d.value() == e -> d.slot();
				case Ast.EachFor f when f.iterable() == e -> f.slot();
				case Ast.NumericFor f when f.from() == e -> f.slot();
				default -> -1;
			};
			rangement = case_ < 0 ? null : new Rangement(s, e);
		}
		String texte() { return texte == null ? texte = Arbre.texte(expression) : texte; }
	}

	private final Map<Ast.Expr, Noeud> noeuds = new IdentityHashMap<>();
	private final Map<Ast.Stmt, int[]> passages = new IdentityHashMap<>();
	private final Map<Integer, Rangement> rangements = new HashMap<>();
	private final List<Pas> pas = new ArrayList<>();
	private int total;
	private Ast.@Nullable Stmt actuelle;
	private @Nullable RunResult resultat;

	private Suivi(CompiledScript script) {
		Arbre.instructions(script.program(), s -> {
			passages.put(s, new int[1]);
			for (Ast.Expr e : Arbre.expressions(s)) Arbre.profondeur(e, x -> noeuds.put(x, new Noeud(s, x, x == e)));
		});
	}

	/** Ce que valait chaque morceau de ces lignes, au dernier passage : « block("Porte") = nil ». Les ordres donnés n'en sont pas. */
	public List<String> valeurs(int combien, int... lignes) {
		Map<String, String> vues = new java.util.LinkedHashMap<>();
		for (int ligne : java.util.Arrays.stream(lignes).distinct().sorted().toArray()) for (Pas p : pas) if (p.ligne() == ligne)
			for (Lue l : p.lues) if (!l.texte().startsWith("act(") && !l.texte().startsWith("gridact(")) vues.put(l.texte(), l.valeur());
		return vues.entrySet().stream().limit(combien).map(e -> e.getKey() + " = " + e.getValue()).toList();
	}

	public static @Nullable Suivi courant() { return courant; }

	/** Essaie le programme sans appliquer ses actions, ses écrans ni ses variables gardées. */
	public static Suivi essayer(CompiledScript script, ScriptHost hote, ScriptLimits limites, String argument, Map<String, ScriptValue> gardees) {
		Suivi suivi = new Suivi(script), avant = courant;
		courant = suivi;
		try {
			suivi.resultat = Interpreter.run(script, hote, limites, argument, gardees);
		} finally {
			courant = avant;
		}
		return suivi;
	}

	public void instruction(Ast.Stmt instruction) {
		int[] n = passages.get(instruction);
		if (n != null) n[0]++;
		nouveauPas(instruction);
		if (instruction instanceof Ast.PersistDecl d) rangements.put(d.slot(), new Rangement(d, null));
	}

	private void nouveauPas(Ast.Stmt instruction) {
		actuelle = instruction;
		total++;
		if (pas.size() < PAS_MAX) pas.add(new Pas(instruction));
	}

	public void valeur(Ast.Expr expression, ScriptValue valeur) {
		Noeud n = noeuds.get(expression);
		if (n == null) return;
		if (n.proprietaire != actuelle) nouveauPas(n.proprietaire);
		n.derniere = valeur;
		n.pas = total;
		if (n.rangement != null && rangements.get(n.case_) != n.rangement) rangements.put(n.case_, n.rangement);
		if (total > PAS_MAX || !n.utile) return;
		Pas p = pas.getLast();
		if (p.lues.size() >= LUES_MAX) return;
		Lue lue = new Lue(n.texte(), valeur);
		for (Lue l : p.lues) if (l.pareille(lue)) return;
		p.lues.add(lue);
	}

	/** Faux si SpaceCraft a changé et que le suivi n'a rien vu passer. */
	public boolean disponible() { return total > 0; }
	public RunResult resultat() { return resultat; }
	public List<Pas> pas() { return pas; }
	public int total() { return total; }
	public boolean coupe() { return total > pas.size(); }
	public int passages(Ast.Stmt s) { int[] n = passages.get(s); return n == null ? 0 : n[0]; }
	public @Nullable ScriptValue derniere(Ast.Expr e) { Noeud n = noeuds.get(e); return n == null ? null : n.derniere; }
	boolean vueDansLePas(Ast.Expr e) { Noeud n = noeuds.get(e); return n != null && n.pas == total; }
	Ast.@Nullable Stmt actuelle() { return actuelle; }
	@Nullable Rangement rangement(int case_) { return rangements.get(case_); }
	Iterable<Map.Entry<Ast.Expr, ScriptValue>> valeurs() {
		return noeuds.values().stream().filter(n -> n.derniere != null).map(n -> Map.entry(n.expression, n.derniere)).toList();
	}
}
