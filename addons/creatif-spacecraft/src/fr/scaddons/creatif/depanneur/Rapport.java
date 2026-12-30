package fr.scaddons.creatif.depanneur;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;

/** Ce qu'une vérification a trouvé, ce qu'elle a contrôlé, et ce qu'elle n'a pas pu contrôler. */
public final class Rapport {
	/** Au-delà, les moins graves ne sont pas envoyées et le rapport le dit. */
	public static final int MAX = 48;
	private final Map<String, Panne> pannes = new LinkedHashMap<>();
	private final EnumSet<Famille> controlees = EnumSet.noneOf(Famille.class);
	private final EnumMap<Famille, Component> nonControlees = new EnumMap<>(Famille.class);
	private final List<Component> chiffres = new ArrayList<>();
	private int coupees;

	public void ajouter(Vue vue, Panne panne) {
		if (panne.grille < 0) panne.grille = vue.grille();
		Panne deja = pannes.get(panne.cle());
		if (deja == null || panne.gravite.ordinal() < deja.gravite.ordinal()) pannes.put(panne.cle(), panne);
	}
	/** Pas de réponse fiable : le joueur lit pourquoi, et la famille n'est jamais dite saine. */
	public void impossible(Famille famille, Component raison) { nonControlees.putIfAbsent(famille, raison); }
	/** Ligne « bon à savoir » du rapport à copier (blocs, masse…). Ni pseudo, ni position, ni nom donné par un joueur. */
	public void chiffre(Component ligne) { if (chiffres.size() < 24) chiffres.add(ligne); }
	void controlee(Famille famille) { controlees.add(famille); }

	/** Les {@value #MAX} premières, dans l'ordre d'envoi. */
	List<Panne> trier() { return couper(visibles()); }
	List<Panne> couper(List<Panne> liste) {
		coupees = Math.max(0, liste.size() - MAX);
		return coupees > 0 ? List.copyOf(liste.subList(0, MAX)) : List.copyOf(liste);
	}

	/** Conséquences cachées, doublons retirés, les plus graves d'abord. */
	public List<Panne> visibles() {
		Set<String> codes = new HashSet<>();
		for (Panne p : pannes.values()) codes.add(p.code);
		// Une cause est au moins aussi grave que la conséquence qu'elle cache, sinon une vraie panne disparaîtrait derrière une note.
		for (boolean change = true; change; ) {
			change = false;
			for (Panne p : pannes.values()) for (Panne c : pannes.values()) if (!c.tranquille && !c.code.equals(p.code) && p.cacheePar.contains(c.code) && c.gravite.ordinal() > p.gravite.ordinal()) { c.gravite = p.gravite; change = true; }
		}
		return pannes.values().stream().filter(p -> p.cacheePar.stream().noneMatch(c -> !c.equals(p.code) && codes.contains(c)))
			.sorted(Comparator.comparing((Panne p) -> p.gravite).thenComparing(p -> -p.poids).thenComparing(p -> p.famille)).toList();
	}
	Set<Famille> controlees() { EnumSet<Famille> s = EnumSet.copyOf(controlees.isEmpty() ? EnumSet.noneOf(Famille.class) : controlees); s.removeAll(nonControlees.keySet()); return s; }
	Map<Famille, Component> nonControlees() { return nonControlees; }
	List<Component> chiffres() { return chiffres; }
	int coupees() { return coupees; }
	/** Toutes les pannes trouvées, conséquences comprises (essais). */
	public java.util.Collection<Panne> toutes() { return pannes.values(); }
}
