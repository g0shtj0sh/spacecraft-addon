package fr.scaddons.creatif.depanneur;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Une panne et sa solution. Construite par {@link #de}. */
public final class Panne {
	public final Famille famille;
	/** Sorte de panne, stable et unique (« air.trou »). */
	public final String code;
	/** Ce dont on parle (« piece:12,3,4 », « bloc:812 ») : après une réparation, la panne suivante du même sujet s'affiche à la suite. Deux pannes de même code et même sujet = une seule. */
	public final String sujet;
	Gravite gravite;
	public final BlockPos cible;
	Component titre, court, cause, etiquette;
	@Nullable Component geste, detail, titreRepare, texteRepare;
	final List<Forme> formes = new ArrayList<>();
	final List<Ligne> code_ = new ArrayList<>();
	final List<Remede> remedes = new ArrayList<>();
	Set<String> cacheePar = Set.of();
	int poids = 5, grille = -1;
	boolean tranquille;

	private Panne(Famille famille, String code, String sujet, Gravite gravite, BlockPos cible) {
		this.famille = famille; this.code = code; this.sujet = sujet; this.gravite = gravite; this.cible = cible.immutable();
		titre = court = cause = etiquette = Component.empty();
	}

	public static Panne de(Famille famille, String code, String sujet, Gravite gravite, BlockPos cible) { return new Panne(famille, code, sujet, gravite, cible); }

	/** {@code titre} : 26 lettres au plus (« La cabine fuit »). {@code court} : 14 lettres au plus, pour l'écran de l'outil (« Cabine »). {@code etiquette} : sur le bloc (« Bloc manquant »). */
	public Panne noms(Component titre, Component court, Component etiquette) { this.titre = titre; this.court = court; this.etiquette = etiquette; return this; }
	/** Une phrase chacun : pourquoi, puis quoi faire. Pas de geste quand il n'y a rien à faire. */
	public Panne texte(Component cause, @Nullable Component geste) { this.cause = cause; this.geste = geste; return this; }
	/** Derrière « Plus » : chiffres, preuve, ce qui suivra. Un chiffre calculé porte « (calculé) ». */
	public Panne detail(Component detail) { this.detail = detail; return this; }
	public Panne programme(List<Ligne> lignes) { code_.addAll(lignes); return this; }
	public Panne repare(Component titre, Component texte) { titreRepare = titre; texteRepare = texte; return this; }
	public Panne forme(Forme forme) {
		int deja = formes.stream().mapToInt(f -> f.cases().size()).sum();
		if (deja < Forme.MAX && !forme.cases().isEmpty()) formes.add(deja + forme.cases().size() <= Forme.MAX ? forme : new Forme(forme.genre(), forme.couleur(), forme.cases().subList(0, Forme.MAX - deja)));
		return this;
	}
	/** Deux au plus, le meilleur d'abord. */
	public Panne remede(@Nullable Remede remede) { if (remede != null && remedes.size() < 2) remedes.add(remede); return this; }
	/** Conséquence : cachée tant qu'une panne d'un de ces codes existe sur la même construction. */
	public Panne cacheePar(String... codes) { cacheePar = Set.of(codes); return this; }
	/** Voulu ou de passage : reste une note, même quand elle cache une conséquence plus grave. */
	public Panne tranquille() { tranquille = true; return this; }
	/** 0 à 10 : à gravité égale, le plus lourd d'abord (5 par défaut). */
	public Panne poids(int poids) { this.poids = poids; return this; }
	public Gravite gravite() { return gravite; }
	public int grille() { return grille; }
	public List<Remede> remedes() { return remedes; }
	/** Tous les textes affichés (essais). */
	public List<Component> textes() { List<Component> l = new ArrayList<>(List.of(titre, court, etiquette, cause)); for (Component c : new Component[] {geste, detail, titreRepare, texteRepare}) if (c != null) l.add(c); for (Remede r : remedes) { l.add(r.bouton()); l.add(r.question()); if (r.suite() != null) l.add(r.suite()); } return l; }
	public Component cause() { return cause; }
	public Component titre() { return titre; }
	String cle() { return grille + "|" + code + "|" + sujet; }
}
