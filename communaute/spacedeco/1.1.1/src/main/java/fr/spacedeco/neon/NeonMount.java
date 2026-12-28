package fr.spacedeco.neon;

/** Comment le néon tient au mur. */
public enum NeonMount {
	/** Collé, dans un rail. */
	FLUSH(2),
	/** Écarté, sur ses pattes : la lumière passe derrière. */
	SPACED(8);

	/** La hauteur du milieu du tube au-dessus du mur, en pixels (32 par bloc). */
	public final int height;

	NeonMount(int height) {
		this.height = height;
	}

	public String id() {
		return this == FLUSH ? "flush" : "spaced";
	}
}
