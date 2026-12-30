package fr.scaddons.creatif.depanneur;

import java.util.List;

/** Une famille de pannes. Sans état : tout ce qui se retient pendant une vérification vit dans les étapes créées ici. Une exception = famille « pas contrôlée », jamais un plantage. */
public interface Controle {
	Famille famille();
	/** Appelé une fois par grille de la construction (coque, puis pièces mobiles et vaisseaux amarrés). Ce qui vaut pour toute la construction : seulement si {@link Vue#principale}. */
	List<Etape> etapes(Vue vue, Rapport rapport);
}
