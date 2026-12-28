package fr.spacedeco.neon;

/** Les trois écritures d'une enseigne. */
public enum SignStyle {
	FUTURE, SCRIPT, FRAME;

	private static final SignStyle[] ALL = values();

	public String id() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}

	public static SignStyle of(int index) {
		return ALL[Math.clamp(index, 0, ALL.length - 1)];
	}
}
