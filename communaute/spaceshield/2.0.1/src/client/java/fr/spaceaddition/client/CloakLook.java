package fr.spaceaddition.client;

/**
 * Ce qu'on voit d'un vaisseau camouflé dans une image. La vague part du générateur, au point {@code (x, y, z)} de ce vaisseau, et son
 * bord est à {@code front} blocs. {@code closing} : elle efface, sinon elle redessine. {@code wave} : elle n'a pas fini.
 * {@code inside} : vu de l'intérieur, rien ne disparaît. {@code crew} : l'équipage, dehors, garde un reflet. {@code seen} : touché, il
 * scintille. {@code slot} : change huit fois par seconde.
 */
record CloakLook(float x, float y, float z, float front, float reach, boolean closing, boolean wave, boolean inside, boolean crew, boolean seen, int slot) {
	/** Largeur de la vague, en blocs. */
	static final float WIDE = 2.6F;

	/** Les pièces animées, les passagers et les lumières s'effacent d'un coup, à mi-chemin. */
	boolean empty() {
		if (inside) {
			return false;
		}
		if (seen) {
			return (CloakRender.hash(slot, 3, 7) & 255) < 120;
		}
		return closing == front > reach / 2;
	}

	/** Disparu pour de bon : plus rien ne bouge. */
	boolean gone() {
		return closing && !wave && !seen && !inside;
	}
}
