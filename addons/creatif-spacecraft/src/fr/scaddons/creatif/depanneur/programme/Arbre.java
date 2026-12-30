package fr.scaddons.creatif.depanneur.programme;

import com.spacecraft.script.Ast;
import com.spacecraft.script.ScriptValue;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Parcours et écriture lisible de l'arbre d'un programme. */
public final class Arbre {
	private Arbre() {}

	/** Expressions portées directement par une instruction (pas celles de ses blocs). */
	public static List<Ast.Expr> expressions(Ast.Stmt instruction) {
		return switch (instruction) {
			case Ast.VarDecl d -> List.of(d.value());
			case Ast.PersistDecl d -> List.of(d.value());
			case Ast.Assign a -> List.of(a.value());
			case Ast.CallStmt c -> List.of(c.call());
			case Ast.If i -> i.conditions();
			case Ast.While w -> List.of(w.condition());
			case Ast.NumericFor f -> f.step() == null ? List.of(f.from(), f.to()) : List.of(f.from(), f.to(), f.step());
			case Ast.EachFor f -> List.of(f.iterable());
			case Ast.Jump j -> List.of();
		};
	}

	public static List<Ast.Block> blocs(Ast.Stmt instruction) {
		return switch (instruction) {
			case Ast.If i -> {
				List<Ast.Block> blocs = new ArrayList<>(i.blocks());
				if (i.otherwise() != null) blocs.add(i.otherwise());
				yield blocs;
			}
			case Ast.While w -> List.of(w.body());
			case Ast.NumericFor f -> List.of(f.body());
			case Ast.EachFor f -> List.of(f.body());
			default -> List.of();
		};
	}

	public static List<Ast.Expr> enfants(Ast.Expr expression) {
		return switch (expression) {
			case Ast.Unary u -> List.of(u.operand());
			case Ast.Binary b -> List.of(b.left(), b.right());
			case Ast.Logical l -> List.of(l.left(), l.right());
			case Ast.Call c -> c.args();
			case Ast.Index i -> List.of(i.target(), i.index());
			default -> List.of();
		};
	}

	/** L'expression et tout ce qu'elle contient, les plus profondes d'abord. */
	public static void profondeur(Ast.Expr expression, Consumer<Ast.Expr> action) {
		for (Ast.Expr enfant : enfants(expression)) profondeur(enfant, action);
		action.accept(expression);
	}

	public static void instructions(Ast.Block bloc, Consumer<Ast.Stmt> action) {
		for (Ast.Stmt instruction : bloc.statements()) {
			action.accept(instruction);
			for (Ast.Block dedans : blocs(instruction)) instructions(dedans, action);
		}
	}

	/** Dernière ligne connue d'une instruction (la ligne d'un « end » n'est pas dans l'arbre). */
	public static int derniereLigne(Ast.Stmt instruction) {
		int[] ligne = {instruction.line()};
		for (Ast.Expr e : expressions(instruction)) profondeur(e, x -> ligne[0] = Math.max(ligne[0], x.line()));
		for (Ast.Block bloc : blocs(instruction)) for (Ast.Stmt s : bloc.statements()) ligne[0] = Math.max(ligne[0], derniereLigne(s));
		return ligne[0];
	}

	/** Valeur telle qu'on l'écrirait dans un programme, coupée si elle est longue. */
	public static String valeur(ScriptValue valeur) {
		String texte = switch (valeur) {
			case ScriptValue.Str s -> '"' + s.value() + '"';
			case ScriptValue.Ref r -> "[" + r.label() + "]";
			case ScriptValue.ListValue l -> "liste de " + l.items().size();
			default -> ScriptValue.display(valeur);
		};
		return texte.length() > 48 ? texte.substring(0, 47) + "…" : texte;
	}

	public static String texte(Ast.Expr expression) {
		String texte = ecrire(expression, false);
		return texte.length() > 80 ? texte.substring(0, 79) + "…" : texte;
	}

	private static String ecrire(Ast.Expr expression, boolean dedans) {
		return switch (expression) {
			case Ast.Literal l -> valeur(l.value());
			case Ast.Local l -> l.name();
			case Ast.Unary u -> (u.op() == Ast.UnaryOp.NOT ? "not " : "-") + ecrire(u.operand(), true);
			case Ast.Binary b -> entourer(ecrire(b.left(), true) + " " + b.op().symbol() + " " + ecrire(b.right(), true), dedans);
			case Ast.Logical l -> entourer(ecrire(l.left(), true) + (l.and() ? " and " : " or ") + ecrire(l.right(), true), dedans);
			case Ast.Call c -> c.function().id() + "(" + String.join(", ", c.args().stream().map(a -> ecrire(a, false)).toList()) + ")";
			case Ast.Index i -> ecrire(i.target(), true) + "[" + ecrire(i.index(), false) + "]";
		};
	}

	private static String entourer(String texte, boolean oui) {
		return oui ? "(" + texte + ")" : texte;
	}
}
