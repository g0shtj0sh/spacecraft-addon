package fr.scaddons.creatif.depanneur.programme;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Deux automatismes qui donnent des ordres contraires à la même machine. Un doute à montrer, jamais une certitude. */
public final class Conflits {
	private Conflits() {}
	public static final int MAX = 32;
	private static final String[][] CONTRAIRES = {{"on", "off"}, {"open", "close"}, {"lock", "unlock"}, {"attach", "detach"}, {"start", "stop"}, {"shoot_on", "shoot_off"},
		{"use_on", "use_off"}, {"requests_on", "requests_off"}, {"blacklist_on", "blacklist_off"}, {"velocity_inc", "velocity_dec"}, {"strength_inc", "strength_dec"},
		{"power_inc", "power_dec"}, {"height_inc", "height_dec"}, {"speed_inc", "speed_dec"}, {"thrust_limit_inc", "thrust_limit_dec"},
		{"transfer_receive", "transfer_eject"}, {"transfer_receive", "transfer_drain"}};

	/** {@code seul} : part de lui-même (programme périodique, minuterie, capteur, événement), sans joueur. */
	public record Ordre(long source, String nomSource, int ligne, boolean seul, long cible, String nomCible, String action, String arg) {}
	public record Conflit(Ordre a, Ordre b) {}

	public static boolean contraires(String a, String argA, String b, String argB) {
		if (a.equals(b)) return a.startsWith("set_") && !argA.equals(argB);
		for (String[] p : CONTRAIRES) if (p[0].equals(a) && p[1].equals(b) || p[0].equals(b) && p[1].equals(a)) return true;
		return false;
	}

	/** Seulement entre deux sources différentes qui partent seules : un bouton n'est pas en conflit, il est pressé. */
	public static List<Conflit> chercher(List<Ordre> ordres) {
		Map<Long, List<Ordre>> parCible = new HashMap<>();
		for (Ordre o : ordres) if (o.seul) parCible.computeIfAbsent(o.cible, k -> new ArrayList<>()).add(o);
		List<Conflit> conflits = new ArrayList<>();
		for (List<Ordre> l : parCible.values()) for (int i = 0; i < l.size(); i++) for (int j = i + 1; j < l.size(); j++) {
			Ordre a = l.get(i), b = l.get(j);
			if (a.source != b.source && conflits.size() < MAX && contraires(a.action, a.arg, b.action, b.arg)
				&& conflits.stream().noneMatch(c -> c.a.cible == a.cible && c.a.source == a.source && c.b.source == b.source)) conflits.add(new Conflit(a, b));
		}
		return conflits;
	}
}
