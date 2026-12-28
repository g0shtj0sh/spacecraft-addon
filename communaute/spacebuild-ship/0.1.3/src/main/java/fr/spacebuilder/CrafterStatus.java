package fr.spacebuilder;

/** Ce que fait le Crafteur, affiché dans son écran et par le voyant du bras. */
public enum CrafterStatus {
	NO_PROJECTOR,
	NO_PLAN,
	PROJECTOR_OFF,
	READY,
	BUILDING,
	MISSING,
	NO_CONTAINER,
	NO_POWER,
	UNREACHABLE,
	DONE;

	private static final CrafterStatus[] VALUES = values();

	public static CrafterStatus byId(int id) {
		return id >= 0 && id < VALUES.length ? VALUES[id] : NO_PROJECTOR;
	}

	/** Le bras travaille ou attend quelque chose : le joueur a lancé la construction. */
	public boolean bad() {
		return this == MISSING || this == NO_CONTAINER || this == NO_POWER || this == UNREACHABLE || this == PROJECTOR_OFF;
	}
}
