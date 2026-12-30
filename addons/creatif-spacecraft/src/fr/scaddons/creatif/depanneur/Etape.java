package fr.scaddons.creatif.depanneur;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Un morceau de vérification, coupé pour tenir 0,5 ms par tick. */
@FunctionalInterface
public interface Etape {
	/** Travaille jusqu'à {@code fin} ({@link System#nanoTime}) au plus ; vrai quand tout est fini. */
	boolean avancer(long fin);

	/** Un petit travail d'un seul coup (moins de 0,2 ms même sur 10 000 blocs, sinon utiliser une boucle). */
	static Etape une(Runnable travail) { return fin -> { travail.run(); return true; }; }

	/** La liste n'est lue qu'au premier passage : elle peut venir d'une étape d'avant. */
	static <T> Etape pourChaque(java.util.function.Supplier<? extends Iterable<T>> liste, Consumer<? super T> travail) {
		return new Etape() {
			private Iterator<T> suite;
			@Override public boolean avancer(long fin) {
				if (suite == null) suite = liste.get().iterator();
				while (suite.hasNext()) { travail.accept(suite.next()); if (System.nanoTime() >= fin) return !suite.hasNext(); }
				return true;
			}
		};
	}

	/** Des étapes choisies au moment de les faire, avec ce que les précédentes ont trouvé. */
	static Etape ensuite(java.util.function.Supplier<List<Etape>> suite) {
		return new Etape() {
			private ArrayDeque<Etape> reste;
			@Override public boolean avancer(long fin) {
				if (reste == null) reste = new ArrayDeque<>(suite.get());
				while (!reste.isEmpty()) {
					if (System.nanoTime() >= fin || !reste.peek().avancer(fin)) return false;
					reste.poll();
				}
				return true;
			}
		};
	}

	/** Répète {@code pas} (quelques microsecondes) tant qu'il rend vrai. */
	static Etape tantQue(BooleanSupplier pas) {
		return fin -> { while (pas.getAsBoolean()) if (System.nanoTime() >= fin) return false; return true; };
	}
}
