package fr.scaddons.creatif.depanneur;

import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;

/** Un dessin vu à travers les murs, en cases de la grille. BOITES : un cadre par case. CHEMIN : un trait qui passe par le centre des cases, avec un sens. */
public record Forme(Genre genre, int couleur, List<BlockPos> cases) {
	public enum Genre { BOITES, CHEMIN }
	/** À poser ou chemin (bleu), en faute (rouge), à regarder (orange), qui marche (vert). */
	public static final int BLEU = 0x58cfe6, ROUGE = 0xff6a52, ORANGE = 0xf0a030, VERT = 0x7bcb6a;
	/** Règle de l'Optimiseur : 256 dessins au plus, toutes formes comprises, tenue par {@link Panne}. */
	public static final int MAX = 256;

	public static Forme boites(int couleur, Collection<BlockPos> cases) { return new Forme(Genre.BOITES, couleur, copie(cases)); }
	public static Forme boite(int couleur, BlockPos pos) { return new Forme(Genre.BOITES, couleur, List.of(pos.immutable())); }
	public static Forme chemin(int couleur, List<BlockPos> cases) { return new Forme(Genre.CHEMIN, couleur, copie(cases)); }
	private static List<BlockPos> copie(Collection<BlockPos> cases) { return cases.stream().limit(MAX).map(BlockPos::immutable).toList(); }
}
