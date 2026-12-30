package fr.scaddons.creatif.depanneur.programme;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Locale;

/** Le nom le plus ressemblant : accents, espaces, fautes de frappe, mot commun. */
public final class Noms {
	private Noms() {}
	static final double SEUIL = 0.45;

	/** Un nom déjà mis à plat : le comparer ne coûte plus que la comparaison des lettres. */
	private record Nom(String plat, List<String> mots, List<String> chiffres) {}
	/** Les noms déjà vus (fil du serveur). Remplis pendant le relevé des blocs, qui s'étale sur plusieurs ticks. */
	private static final Map<String, Nom> VUS = new HashMap<>();
	private static final int VUS_MAX = 4_096;

	/** Prépare un nom à l'avance. */
	public static void preparer(String s) { de(s); }

	private static Nom de(String s) {
		Nom n = VUS.get(s);
		if (n != null) return n;
		if (VUS.size() >= VUS_MAX) VUS.clear();
		String simple = simple(s);
		StringBuilder plat = new StringBuilder(simple.length());
		List<String> mots = new ArrayList<>(), chiffres = new ArrayList<>();
		int mot = -1, nombre = -1;
		for (int i = 0; i <= simple.length(); i++) {
			char c = i < simple.length() ? simple.charAt(i) : ' ';
			boolean separe = c == '_' || c == '-' || c == '.' || c == ' ' || c >= '\t' && c <= '\r', chiffre = c >= '0' && c <= '9';
			if (!separe) { plat.append(c); if (mot < 0) mot = i; } else if (mot >= 0) { mots.add(simple.substring(mot, i)); mot = -1; }
			if (chiffre) { if (nombre < 0) nombre = i; } else if (nombre >= 0) { chiffres.add(simple.substring(nombre, i)); nombre = -1; }
		}
		n = new Nom(plat.toString(), mots, chiffres);
		VUS.put(s, n);
		return n;
	}

	private record Note(String nom, double note) {}

	public static List<String> proches(String voulu, Collection<String> connus, int combien) {
		return connus.stream().distinct().filter(n -> !n.isBlank() && !n.equals(voulu)).map(n -> new Note(n, ressemblance(voulu, n))).filter(n -> n.note >= SEUIL)
			.sorted(Comparator.comparingDouble((Note n) -> -n.note).thenComparing(Note::nom)).limit(combien).map(Note::nom).toList();
	}

	/** Le même nom mal écrit : accents, majuscules, espaces, ou une seule lettre d'un mot. « Porte 1 » et « Porte 2 » sont deux blocs. */
	public static List<String> surs(String voulu, Collection<String> connus, int combien) {
		return connus.stream().distinct().filter(n -> !n.isBlank() && !n.equals(voulu) && memeNom(voulu, n)).sorted().limit(combien).toList();
	}

	static boolean memeNom(String a, String b) {
		Nom x = de(a), y = de(b);
		if (!x.chiffres.equals(y.chiffres)) return false;
		if (!x.plat.isEmpty() && x.plat.equals(y.plat)) return true;
		if (x.mots.size() != y.mots.size()) return false;
		int fautes = 0;
		for (int i = 0; i < x.mots.size(); i++) {
			String m = x.mots.get(i), n = y.mots.get(i);
			if (m.equals(n)) continue;
			if (Math.min(m.length(), n.length()) < 4 || Math.abs(m.length() - n.length()) > 1 || distance(m, n) > 1) return false;
			fautes++;
		}
		return fautes == 1;
	}

	/** 1 : pareil aux accents, espaces et majuscules près. */
	public static double ressemblance(String a, String b) {
		Nom x = de(a), y = de(b);
		if (x.plat.isEmpty() || y.plat.isEmpty()) return 0;
		if (x.plat.equals(y.plat)) return 1;
		int grand = Math.max(x.plat.length(), y.plat.length());
		long communs = x.mots.stream().filter(s -> s.length() > 2 && y.mots.contains(s)).distinct().count();
		// Longueurs trop différentes et aucun mot commun : la note ne peut pas atteindre le seuil.
		if (communs == 0 && 1.0 - (double) Math.abs(x.plat.length() - y.plat.length()) / grand < SEUIL) return 0;
		double lettres = 1.0 - (double) distance(x.plat, y.plat) / grand;
		return Math.min(0.99, Math.max(lettres, communs == 0 ? 0 : 0.35 + 0.5 * communs / Math.max(x.mots.size(), y.mots.size()) + 0.1 * lettres));
	}

	private static String simple(String s) {
		for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= 128) return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
		return s.toLowerCase(Locale.ROOT);
	}

	/** Lettres à changer, ajouter, enlever ou échanger avec la voisine. */
	static int distance(String a, String b) {
		int[] avant2 = new int[b.length() + 1], avant = new int[b.length() + 1], ici = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) avant[j] = j;
		for (int i = 1; i <= a.length(); i++) {
			ici[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int cout = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				ici[j] = Math.min(Math.min(ici[j - 1], avant[j]) + 1, avant[j - 1] + cout);
				if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) ici[j] = Math.min(ici[j], avant2[j - 2] + 1);
			}
			int[] t = avant2; avant2 = avant; avant = ici; ici = t;
		}
		return avant[b.length()];
	}
}
