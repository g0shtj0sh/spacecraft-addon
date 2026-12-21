package fr.spacecraftsuit.client.model;

/** Matière d'un bloc de modèle : elle décide de sa couleur et de son grain. */
public enum Material {
	/** Couleur principale choisie par le joueur. */
	MAIN(0),
	/** Couleur de détail choisie par le joueur. */
	DETAIL(0),
	/** Tissu et joints souples. */
	FABRIC(0x34373D),
	METAL(0xA4ACB5),
	/** Voyants et lampes : couleur choisie, visibles dans le noir. */
	GLOW(0),
	/** Yeux d'un masque : rouges, ou de la couleur de la visière si elle n'est pas transparente. */
	EYES(0),
	/** Flamme de propulseur : couleur des lumières, s'efface vers le bas. */
	FLAME(0),
	/** Vitre du casque. */
	GLASS(0);

	private final int fixedColor;

	Material(int fixedColor) {
		this.fixedColor = fixedColor;
	}

	public int fixedColor() {
		return fixedColor;
	}
}
