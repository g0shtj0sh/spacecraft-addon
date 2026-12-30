package fr.scaddons.creatif.client.depanneur;

import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.depanneur.Paquets.VuePanne;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

/** Ligne au-dessus de la barre, aide de 5 s, étiquette sur la cible et balayage. */
final class DepanneurHud {
	private DepanneurHud() {}

	/** Sous le chat : il passe toujours devant nous. */
	static void init() { HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "depanneur"), DepanneurHud::dessiner); }

	/** Notre pixel d'interface, en pixels d'interface du jeu. */
	static float unite() {
		var f = Minecraft.getInstance().getWindow();
		return (float) (Choix.unite(f.getGuiScale(), f.getHeight()) / f.getGuiScale());
	}

	private static void dessiner(GuiGraphicsExtractor g, DeltaTracker temps) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.hud.isHidden() || !DepanneurClient.actif(mc)) return;
		long t = DepanneurClient.maintenant();
		float k = unite(), l = g.guiWidth(), h = g.guiHeight();
		if (DepanneurClient.enMain(mc)) balayage(g, l, h, (t - DepanneurClient.balayageDepuis) / 700F);
		etiquette(g, mc.font, k, l, h, temps.getGameTimeDeltaPartialTick(true));
		if (mc.gui.screen() != null) return;
		// En survie (opérateur), les cœurs, la faim et le nom de l'objet prennent la place au-dessus de la barre.
		float base = mc.player.isCreative() ? 0 : 40;
		ligne(g, mc.font, k, l, h - base, t);
		aide(g, mc.font, k, l, h - base, t);
	}

	private static void ligne(GuiGraphicsExtractor g, Font police, float k, float l, float h, long t) {
		String texte, icone = null;
		int couleur = 0;
		VuePanne p = DepanneurClient.montree();
		if (DepanneurClient.message != null && t - DepanneurClient.messageDepuis < 3000) texte = DepanneurClient.message;
		else if (DepanneurClient.enCours) texte = DepanneurClient.t("interface.verification", DepanneurClient.avance);
		else if (DepanneurClient.rapport == null) return;
		else if (DepanneurClient.enVol()) { var v = DepanneurClient.vol(); texte = DepanneurClient.verdict(v); icone = DepanneurClient.icone(v); couleur = DepanneurClient.couleur(v); }
		else if (p != null) {
			texte = DepanneurClient.guide ? DepanneurClient.texteGuide() : p.titre().getString();
			icone = DepanneurClient.icone(p.famille());
			couleur = DepanneurClient.guide ? Dessin.CYAN : DepanneurClient.couleur(p);
		} else if (DepanneurClient.rapport.controlees().isEmpty()) texte = DepanneurClient.t("interface.rien_du_tout");
		else { texte = DepanneurClient.sansPanne(); boolean tout = DepanneurClient.rapport.nonControlees().isEmpty(); icone = tout ? "ok" : "q"; couleur = tout ? Dessin.VERT : Dessin.ORANGE; }
		int lt = police.width(texte), lw = 4 + (icone == null ? 0 : 13) + lt + 4;
		List<Dessin.Op> o = new ArrayList<>(List.of(new Dessin.Rect(0, 0, lw, 12, Dessin.FOND_ETIQUETTE, 0)));
		if (icone != null) o.add(new Dessin.Icone(4, 1, 9, icone, couleur));
		o.add(new Dessin.Mot(lw - 4 - lt, 2, texte, Dessin.BLANC, 1, true));
		poser(g, police, o, Math.round(l / 2 - lw * k / 2), h - 23 - 12 * k, k);
	}

	private static void aide(GuiGraphicsExtractor g, Font police, float k, float l, float h, long t) {
		long age = t - DepanneurClient.aideDepuis;
		if (age >= 5600 || DepanneurClient.guide || !DepanneurClient.serveur()) return;
		int alpha = age < 5000 ? 255 : (int) (255 * (5600 - age) / 600);
		if (alpha < 8) return;
		boolean pannes = DepanneurClient.montree() != null || DepanneurClient.enVol() && !DepanneurClient.visibles().isEmpty();
		String[][] lignes = pannes ? new String[][] {{"interface.clic_gauche", "interface.solution"}, {"interface.maj_molette", "interface.panne_suivante"}}
			: new String[][] {{"interface.clic_droit", "interface.tout_verifier"}, {"interface.maj_droit", "interface.choisir"}};
		List<Dessin.Op> o = new ArrayList<>();
		for (int i = 0; i < lignes.length; i++) {
			String geste = DepanneurClient.t(lignes[i][0]);
			o.add(new Dessin.Mot(4, 1 + i * 10, geste, alpha << 24 | Dessin.CYAN & 0xffffff, 1, true));
			o.add(new Dessin.Mot(4 + police.width(geste + " "), 1 + i * 10, DepanneurClient.t(lignes[i][1]), alpha << 24 | Dessin.TEXTE & 0xffffff, 1, true));
		}
		poser(g, police, o, l / 2 - 91, h - 46 - 22 * k, k);
	}

	private static void etiquette(GuiGraphicsExtractor g, Font police, float k, float l, float h, float pt) {
		VuePanne p = DepanneurClient.montree();
		if (p == null || DepanneurClient.enCours || DepanneurClient.ouvert != null && DepanneurClient.ouvert != DepanneurClient.Ouvert.FICHE || !DepanneurMonde.vu()) return;
		var repere = DepanneurClient.repere(p.grille(), pt);
		if (repere == null) return;
		Vec3 cible = repere.monde(Vec3.atCenterOf(p.cible()));
		Vec3 rel = cible.subtract(DepanneurMonde.camera);
		Vector4f v = new Vector4f((float) rel.x, (float) rel.y + .5F, (float) rel.z, 1);
		DepanneurMonde.VUE.transform(v);
		boolean derriere = v.z > 0;
		DepanneurMonde.PROJECTION.transform(v);
		// Divisé par w signé : derrière la caméra, Choix remet le bon côté.
		float w = Math.abs(v.w) < 1e-4F ? 1e-4F : v.w, nx = v.x / w, ny = v.y / w;
		String nom = p.etiquette().getString() + " · " + DepanneurClient.t("interface.metres", Math.round(cible.distanceTo(DepanneurMonde.camera)));
		float largeur = (police.width(nom + " ◄") + 8) * k, droite = Minecraft.getInstance().gui.screen() instanceof CarteEcran c ? Math.min(l, c.bord()) : l;
		Choix.Place place = Choix.etiquette(nx, ny, derriere, largeur, 13 * k, l, h, droite, k);
		if (place.loin()) nom = place.gauche() ? "◄ " + nom : nom + " ►";
		int lt = police.width(nom), lw = lt + 8;
		int couleur = DepanneurClient.poses(p).isEmpty() ? DepanneurClient.couleur(p) : Dessin.CYAN;
		poser(g, police, List.of(new Dessin.Rect(0, 0, lw, 12, Dessin.FOND_ETIQUETTE, 0), new Dessin.Rect(0, 12, lw, 1, couleur, 1), new Dessin.Mot(4, 2, nom, Dessin.BLANC, 1, true)),
			place.x(), place.y(), k);
	}

	/** L'onde brève d'une vérification. */
	private static void balayage(GuiGraphicsExtractor g, float l, float h, float a) {
		if (a < 0 || a >= 1) return;
		float e = 1 - (1 - a) * (1 - a), cx = l * .62F, cy = h * .7F, coin = (float) Math.hypot(cx, cy), r = coin * .41F * (.1F + 3.3F * e);
		int couleur = (int) (0x40 * (1 - e)) << 24 | 0x58cfe6, ep = Math.max(2, Math.round(r * .05F)), n = (int) Math.min(400, 6.3F * r / ep) + 8;
		for (int i = 0; i < n; i++) {
			double t = Math.PI * 2 * i / n;
			int x = (int) (cx + r * Math.cos(t)), y = (int) (cy + r * Math.sin(t));
			if (x > -ep && x < l && y > -ep && y < h) g.fill(x, y, x + ep, y + ep, couleur);
		}
	}

	private static void poser(GuiGraphicsExtractor g, Font police, List<Dessin.Op> ops, float x, float y, float k) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		Peinture.peindre(g, police, ops);
		g.pose().popMatrix();
	}
}
