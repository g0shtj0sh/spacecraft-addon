package fr.scaddons.creatif.client.depanneur;

import fr.scaddons.creatif.client.depanneur.Dessin.Icone;
import fr.scaddons.creatif.client.depanneur.Dessin.Mot;
import fr.scaddons.creatif.client.depanneur.Dessin.Op;
import fr.scaddons.creatif.client.depanneur.Dessin.Rect;
import fr.scaddons.creatif.depanneur.Ligne;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;

/** Mise en page de la petite carte, aux mesures de la maquette validée (unités d'interface). */
public final class CarteMise {
	private CarteMise() {}

	public static final int LARGEUR = 176, LARGEUR_OPTIONS = 200, CORPS_MAX = 82, VOL_MAX = 94, BANDEAU_H = 16, POINT_H = 12, BOUTON_H = 14, LIGNE = 10;
	private static final int FOND = 0xf022272c, BORD = 0xff0e1114, BT = 0xff3a4149, BT_SURVOL = 0xff4a535d, FORT = 0xff2a7587, FORT_SURVOL = 0xff3a98ae;

	public enum Genre { TEXTE, GESTE, SUR, REFUS }
	public record Par(String texte, Genre genre) {}
	public record Bouton(String texte, String action, boolean fort) {}
	public record Fam(String icone, String nom, boolean mal) {}
	/** {@code lien} : « Plus » ou « Moins », null sans détail. {@code detail} : null tant que replié. {@code familles} : la grille des options, sinon null. */
	public record Carte(String icone, int couleur, String titre, @Nullable String lien, List<Par> corps, List<Ligne> code,
		@Nullable List<Par> detail, List<Ligne> detailCode, List<Bouton> boutons, @Nullable List<Fam> familles, @Nullable Bandeau bandeau, @Nullable Vol vol, boolean retour) {
		public Carte(String icone, int couleur, String titre, @Nullable String lien, List<Par> corps, List<Ligne> code, @Nullable List<Par> detail, List<Ligne> detailCode, List<Bouton> boutons, @Nullable List<Fam> familles) {
			this(icone, couleur, titre, lien, corps, code, detail, detailCode, boutons, familles, null, null, false);
		}
		public Carte avec(Bandeau b) { return new Carte(icone, couleur, titre, lien, corps, code, detail, detailCode, boutons, familles, b, vol, retour); }
		public Carte avec(Vol v) { return new Carte(icone, couleur, titre, lien, corps, code, detail, detailCode, boutons, familles, bandeau, v, retour); }
		/** Flèche « ‹ » devant le titre. */
		public Carte avecRetour(boolean oui) { return new Carte(icone, couleur, titre, lien, corps, code, detail, detailCode, boutons, familles, bandeau, vol, oui); }
	}
	/** Le bouton « Décollage », au-dessus des familles. */
	public record Bandeau(String nom, String question) {}
	/** {@code action} : null si la ligne ne s'ouvre pas. */
	public record PointVol(String icone, int couleur, String texte, @Nullable String action) {}
	public record Nombre(String nom, String valeur, int couleur) {}
	/** Le corps de « Décollage » : points en faute, une phrase, points bons sur deux colonnes, chiffres, puis « N autres points : bons ». */
	public record Vol(List<PointVol> lignes, String phrase, int couleurPhrase, List<String> bons, List<Nombre> nombres, String reste) {}
	public record Zone(float x, float y, float l, float h, String action) {
		public boolean sur(double px, double py) { return px >= x && px < x + l && py >= y && py < y + h; }
	}
	/** {@code defilMax} : de combien le corps peut encore descendre en tout ; 0 s'il tient. */
	public record Mise(List<Op> ops, List<Zone> zones, int largeur, int hauteur, int corpsY, int corpsH, int defil, int defilMax) {
		public @Nullable String action(double px, double py) {
			for (Zone z : zones) if (z.sur(px, py)) return z.action;
			return null;
		}
		public boolean dedans(double px, double py) { return px >= 0 && px < largeur && py >= 0 && py < hauteur; }
	}
	private record Posee(int y, int h, List<Op> ops, @Nullable String action) {
		Posee(int y, int h, List<Op> ops) { this(y, h, ops, null); }
	}

	/** {@code sx}, {@code sy} : la souris dans le repère de la carte. */
	public static Mise placer(Carte c, int defil, double sx, double sy, ToIntFunction<String> mesure) {
		int w = c.familles != null ? LARGEUR_OPTIONS : LARGEUR;
		List<Op> ops = new ArrayList<>();
		List<Zone> zones = new ArrayList<>();
		// En-tête : icône, titre, Plus, ×
		int droite = w - 5, xl = mesure.applyAsInt("×") + 6;
		droite -= xl;
		bande(ops, zones, "fermer", "×", droite, 4, xl, Dessin.GRIS, sx, sy, mesure);
		if (c.lien != null) {
			int l = mesure.applyAsInt(c.lien) + 6;
			droite -= l + 4;
			bande(ops, zones, "detail", c.lien, droite, 4, l, Dessin.CYAN, sx, sy, mesure);
		}
		int gauche = 0;
		if (c.retour) {
			gauche = mesure.applyAsInt("‹") + 4;
			bande(ops, zones, "retour", "‹", 2, 4, gauche + 2, Dessin.CYAN, sx, sy, mesure);
		}
		ops.add(new Icone(5 + gauche, 4, 9, c.icone, c.couleur));
		List<String> titre = Dessin.couper(c.titre, droite - 4 - 18 - gauche, mesure);
		for (int i = 0; i < titre.size(); i++) ops.add(new Mot(18 + gauche, 4 + i * LIGNE, titre.get(i), Dessin.BLANC, 1, false));
		int y = 1 + 3 + LIGNE * titre.size() + 2, corpsY = y, corpsH = 0, max = 0;
		if (c.familles != null) {
			if (c.bandeau != null) {
				Zone z = new Zone(5, y, w - 10, BANDEAU_H, "decollage");
				zones.add(z);
				boolean survol = z.sur(sx, sy);
				ops.add(new Rect(5, y, w - 10, BANDEAU_H, survol ? Dessin.BLANC : BORD, 1));
				ops.add(new Rect(6, y + 1, w - 12, BANDEAU_H - 2, survol ? FORT_SURVOL : FORT, 2));
				ops.add(new Icone(9, y + 4, 9, "vol", Dessin.BLANC));
				ops.add(new Mot(22, y + 4, c.bandeau.nom, Dessin.BLANC, 1, false));
				int apres = 22 + mesure.applyAsInt(c.bandeau.nom + " ");
				ops.add(new Mot(apres, y + 4, c.bandeau.question, 0xffbfe3ec, Dessin.reduit(c.bandeau.question, 1, w - 9 - apres, mesure), false));
				y += BANDEAU_H + 3;
			}
			int cl = (w - 2 - 8 - 2) / 2;
			for (int i = 0; i < c.familles.size(); i++) {
				Fam f = c.familles.get(i);
				int x = 5 + (i % 2) * (cl + 2), yy = y + (i / 2) * (BOUTON_H + 2);
				bouton(ops, zones, "famille:" + i, x, yy, cl, false, sx, sy);
				ops.add(new Icone(x + 4, yy + 3, 9, f.icone, f.mal ? Dessin.ORANGE : Dessin.ETEINT));
				float e = Dessin.reduit(f.nom, 1, cl - 19, mesure);
				ops.add(new Mot(x + 17, yy + 3, f.nom, f.mal ? Dessin.ORANGE : Dessin.TEXTE, e, false));
			}
			int rangs = (c.familles.size() + 1) / 2;
			y += rangs * (BOUTON_H + 2) - 2 + 4;
		} else {
			List<Posee> corps = new ArrayList<>();
			int cy = c.vol == null ? 0 : vol(corps, c.vol, sx, sy + defil - corpsY, mesure);
			cy = paragraphes(corps, c.corps, cy, mesure);
			cy = programme(corps, c.code, cy, mesure);
			if (c.detail != null) {
				cy += 3;
				corps.add(new Posee(cy, 1, List.of(new Rect(6, cy, w - 12, 1, BT, 1))));
				cy += 4;
				cy = paragraphes(corps, c.detail, cy, mesure);
				cy = programme(corps, c.detailCode, cy, mesure);
			}
			int tout = cy + (c.vol != null && c.boutons.isEmpty() ? 0 : 3);
			corpsH = Math.min(tout, c.vol == null ? CORPS_MAX : VOL_MAX);
			max = tout - corpsH;
			defil = Math.clamp(defil, 0, max);
			for (Posee p : corps) if (p.y - defil >= 0 && p.y + p.h - defil <= corpsH) {
				for (Op o : p.ops) ops.add(decaler(o, corpsY - defil));
				if (p.action != null) zones.add(new Zone(6, p.y + corpsY - defil, w - 12, p.h, p.action));
			}
			// Fondu du bas tant qu'il reste à lire.
			if (max - defil > 2) for (int i = 0; i < 4; i++) ops.add(new Rect(1, corpsY + corpsH - 16 + i * 4, w - 2, 4, 0x22272c | new int[] {0x20, 0x50, 0x90, 0xc8}[i] << 24, 2));
			y += corpsH + 1;
			int x = 5;
			for (Bouton b : c.boutons) {
				int bl = Math.min(mesure.applyAsInt(b.texte) + 12, w - 10);
				if (x > 5 && x + bl > w - 5) { x = 5; y += BOUTON_H + 3; }
				bouton(ops, zones, b.action, x, y, bl, b.fort, sx, sy);
				ops.add(new Mot(x + 6, y + 3, b.texte, b.fort ? Dessin.BLANC : Dessin.TEXTE, Dessin.reduit(b.texte, 1, bl - 12, mesure), false));
				x += bl + 3;
			}
			y += c.boutons.isEmpty() ? 3 : BOUTON_H + 4;
		}
		int h = y + 1;
		List<Op> tout = new ArrayList<>(List.of(new Rect(0, 0, w, h, BORD, 0), new Rect(1, 1, w - 2, h - 2, FOND, 0)));
		tout.addAll(ops);
		return new Mise(tout, zones, w, h, corpsY, corpsH, defil, max);
	}

	private static void bande(List<Op> ops, List<Zone> zones, String action, String texte, int x, int y, int l, int couleur, double sx, double sy, ToIntFunction<String> mesure) {
		Zone z = new Zone(x, y, l, 9, action);
		zones.add(z);
		if (z.sur(sx, sy)) ops.add(new Rect(x, y, l, 9, BT_SURVOL, 1));
		ops.add(new Mot(x + 3, y, texte, couleur, 1, false));
	}

	private static void bouton(List<Op> ops, List<Zone> zones, String action, int x, int y, int l, boolean fort, double sx, double sy) {
		Zone z = new Zone(x, y, l, BOUTON_H, action);
		zones.add(z);
		boolean survol = z.sur(sx, sy);
		ops.add(new Rect(x, y, l, BOUTON_H, survol ? Dessin.BLANC : BORD, 1));
		ops.add(new Rect(x + 1, y + 1, l - 2, BOUTON_H - 2, fort ? survol ? FORT_SURVOL : FORT : survol ? BT_SURVOL : BT, 2));
	}

	/** {@code sy} : la souris comptée depuis le haut du corps, défilement compris. */
	private static int vol(List<Posee> corps, Vol v, double sx, double sy, ToIntFunction<String> mesure) {
		int y = 0, l = LARGEUR - 12;
		for (PointVol p : v.lignes) {
			List<Op> o = new ArrayList<>();
			if (p.action != null) {
				o.add(new Rect(6, y, l, POINT_H, sx >= 6 && sx < 6 + l && sy >= y && sy < y + POINT_H ? BT_SURVOL : BT, 1));
				o.add(new Mot(6 + l - 3 - mesure.applyAsInt("›"), y + 2, "›", Dessin.CYAN, 1, false));
			}
			o.add(new Icone(8, y + 1, 9, p.icone, p.couleur));
			o.add(new Mot(21, y + 2, p.texte, Dessin.TEXTE, Dessin.reduit(p.texte, 1, l - 15 - (p.action == null ? 2 : 11), mesure), false));
			corps.add(new Posee(y, POINT_H, o, p.action));
			y += p.action == null ? POINT_H : POINT_H + 1;
		}
		if (!v.phrase.isEmpty()) for (String s : Dessin.couper(v.phrase, l - 4, mesure)) { corps.add(new Posee(y, 9, List.of(new Mot(8, y, s, v.couleurPhrase, 1, false)))); y += LIGNE; }
		for (int i = 0; i < v.bons.size(); i += 2) {
			List<Op> o = new ArrayList<>();
			for (int k = 0; k < 2 && i + k < v.bons.size(); k++) {
				int x = 8 + k * l / 2;
				o.add(new Icone(x, y, 9, "ok", Dessin.VERT));
				o.add(new Mot(x + 13, y + 1, v.bons.get(i + k), Dessin.TEXTE, Dessin.reduit(v.bons.get(i + k), 1, l / 2F - 17, mesure), false));
			}
			corps.add(new Posee(y, LIGNE, o));
			y += LIGNE;
		}
		if (!v.nombres.isEmpty()) {
			y += 2;
			corps.add(new Posee(y, 1, List.of(new Rect(6, y, l, 1, BT, 1))));
			y += 3;
			for (Nombre n : v.nombres) {
				int nl = mesure.applyAsInt(n.nom);
				float e = Dessin.reduit(n.valeur, 1, l - 8 - nl, mesure);
				corps.add(new Posee(y, 9, List.of(new Mot(8, y, n.nom, Dessin.GRIS, 1, false), new Mot(4 + l - mesure.applyAsInt(n.valeur) * e, y, n.valeur, n.couleur, e, false))));
				y += LIGNE;
			}
		}
		if (!v.reste.isEmpty()) {
			corps.add(new Posee(y, POINT_H, List.of(new Icone(8, y + 1, 9, "ok", Dessin.VERT), new Mot(21, y + 2, v.reste, Dessin.GRIS, Dessin.reduit(v.reste, 1, l - 17, mesure), false))));
			y += POINT_H;
		}
		return y;
	}

	private static int paragraphes(List<Posee> corps, List<Par> pars, int y, ToIntFunction<String> mesure) {
		for (Par p : pars) {
			int couleur = switch (p.genre) { case TEXTE -> Dessin.TEXTE; case GESTE -> Dessin.CYAN; case SUR -> Dessin.GRIS; case REFUS -> Dessin.ORANGE; };
			for (String s : Dessin.couper(p.texte, LARGEUR - 12, mesure)) { corps.add(new Posee(y, 9, List.of(new Mot(6, y, s, couleur, 1, false)))); y += LIGNE; }
		}
		return y;
	}

	private static int programme(List<Posee> corps, List<Ligne> lignes, int y, ToIntFunction<String> mesure) {
		if (lignes.isEmpty()) return y;
		y += 2;
		for (Ligne l : lignes) {
			String numero = l.style() == Ligne.Style.AVANT ? "-" : l.style() == Ligne.Style.APRES ? "+" : String.valueOf(l.numero());
			int fond = switch (l.style()) { case AVANT, FAUTIVE -> 0xff5a2720; case APRES -> 0xff234a26; case ERREUR -> 0xff4a3a1a; default -> BORD; };
			int texte = switch (l.style()) { case AVANT, FAUTIVE -> 0xffffc3b6; case APRES -> 0xffc6f3bd; default -> Dessin.TEXTE; };
			int marge = mesure.applyAsInt(numero + " ");
			// Les espaces de début font partie du programme : on les garde.
			String t = l.texte().replace('\t', ' '), sans = t.stripLeading();
			int retrait = Math.min(mesure.applyAsInt(t.substring(0, t.length() - sans.length())), 40);
			List<String> morceaux = Dessin.couper(sans, LARGEUR - 16 - marge - retrait, mesure);
			for (int i = 0; i < morceaux.size(); i++) {
				List<Op> o = new ArrayList<>();
				o.add(new Rect(6, y, LARGEUR - 12, LIGNE, fond, 1));
				if (i == 0) o.add(new Mot(9, y + 1, numero, 0xff75808a, 1, false));
				o.add(new Mot(9 + marge + retrait, y + 1, morceaux.get(i), texte, 1, false));
				corps.add(new Posee(y, LIGNE, o));
				y += LIGNE;
			}
		}
		return y;
	}

	private static Op decaler(Op o, int dy) {
		return switch (o) {
			case Rect r -> new Rect(r.x(), r.y() + dy, r.l(), r.h(), r.argb(), r.couche());
			case Mot m -> new Mot(m.x(), m.y() + dy, m.texte(), m.argb(), m.echelle(), m.ombre());
			case Icone i -> new Icone(i.x(), i.y() + dy, i.taille(), i.nom(), i.argb());
		};
	}
}
