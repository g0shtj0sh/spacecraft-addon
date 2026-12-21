package fr.spacecraftsuit;

/** Ce que le scaphandre laisse voir de son état, tassé dans un octet pour être envoyé aux joueurs proches. */
/** @param jetFlying jetpack allumé et pieds en l'air : de quoi animer le vol */
public record SuitStatus(boolean helmetClosed, Oxygen oxygen, boolean thrusting, boolean fogged, boolean jetFlying) {
	public static final SuitStatus CALM = new SuitStatus(false, Oxygen.GOOD, false, false, false);
	private static final double LOW = 0.25;
	private static final double CRITICAL = 0.10;

	public enum Oxygen {
		GOOD, LOW, CRITICAL;

		private static final Oxygen[] ALL = values();
	}

	/** @param openAir le joueur respire l'air du dehors : un réservoir vide n'est pas un danger, pas d'alarme rouge */
	public static SuitStatus of(boolean helmetClosed, double oxygenFraction, boolean asphyxia, boolean openAir, boolean thrusting, boolean jetFlying) {
		Oxygen oxygen = asphyxia || oxygenFraction < CRITICAL && !openAir ? Oxygen.CRITICAL : oxygenFraction < LOW ? Oxygen.LOW : Oxygen.GOOD;
		return new SuitStatus(helmetClosed, oxygen, thrusting, helmetClosed && oxygen == Oxygen.CRITICAL, jetFlying);
	}

	public byte pack() {
		return (byte) ((helmetClosed ? 1 : 0) | oxygen.ordinal() << 1 | (thrusting ? 8 : 0) | (fogged ? 16 : 0) | (jetFlying ? 32 : 0));
	}

	public static SuitStatus unpack(byte bits) {
		return new SuitStatus((bits & 1) != 0, Oxygen.ALL[Math.min(bits >> 1 & 3, 2)], (bits & 8) != 0, (bits & 16) != 0, (bits & 32) != 0);
	}
}
