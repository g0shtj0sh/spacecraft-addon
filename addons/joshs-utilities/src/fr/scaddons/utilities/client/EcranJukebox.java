package fr.scaddons.utilities.client;

import fr.scaddons.utilities.*;
import java.util.*;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.input.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

/** L'écran du jukebox, d'après les maquettes validées (modeles-jukebox/ecrans) : la musique, les enceintes, et les réglages de ce joueur seul. */
public final class EcranJukebox extends Ecran {
    private static final int MUSIQUE = 0, ENCEINTES = 1, MOI = 2, LIGNES = 4; /** Sans Simple Voice Chat chez lui, ce joueur n'entend ni les MP3 ni les radios. */ private static final boolean VOCAL = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat");
    /** Un curseur à l'écran : son numéro, sa place, ses bornes, et quoi faire quand on le lâche. */
    private record Curseur(int id, int x, int y, int l, int min, int max, IntConsumer fin) { }
    private final List<Curseur> curseurs = new ArrayList<>(); private Curseur tenu; private int valeur, montree = -1; private long lache;
    private int page, defile; private boolean liste; private long demandee; private EditBox adresse; private List<JukeboxEnvois.Ligne> musiques; private final float[] niveaux = new float[39]; private long niveauLu; private String envoye; private int reponses;

    public EcranJukebox(ModuleMenu m, Inventory inv, Component titre) { super(m, inv, titre, 300, 190); }
    @Override protected void init() {
        super.init();
        String avant = adresse == null ? "" : adresse.getValue(); adresse = new EditBox(font, leftPos + 14, topPos + 167, 214, 10, mot("jukebox.adresse")); adresse.setBordered(false); adresse.setMaxLength(400); adresse.setTextColor(BLANC); adresse.setValue(avant); adresse.setHint(mot("jukebox.titre").withColor(TEXT_DIM & 0xFFFFFF)); addRenderableWidget(adresse);
    }
    public void recevoir(JukeboxEnvois.Catalogue c) { musiques = c.lignes(); }
    private void texte(byte quoi, String s) { ClientPlayNetworking.send(new JukeboxEnvois.Texte(menu.containerId, quoi, s)); }
    private void ajouter() { String s = adresse.getValue().strip(); if (s.isEmpty()) return; reponses = t.getIntOr("reponses", 0); envoye = s; texte(JukeboxEnvois.AJOUTER, s); adresse.setValue(""); }
    private boolean oui(String c) { return t.getBooleanOr(c, false); }
    private static Component temps(int s) { return Component.literal(s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)); }

    // --- en-tête : les trois pages, et l'état à droite
    @Override void pageJukebox() {
        curseurs.clear(); adresse.visible = page == MUSIQUE && oui("peut") && (SonYoutube.question() == null || plusTard); if (!adresse.visible && adresse.isFocused()) { adresse.setFocused(false); setFocused(null); }
        int x = 58; for (int i = 0; i < 3; i++) { int p = i; Component m = mot("jukebox.page." + i); int l = font.width(m); t(x, 4, m, page == i ? AMBER : sur(x - 3, 1, l + 6, 14) ? BLANC : TEXT_DIM); if (page == i) r(x, 13, x + l, 15, AMBER); zone(x - 3, 1, l + 6, 14, () -> { page = p; defile = 0; }); x += l + 9; }
        etatCourt(x); switch (page) { case MUSIQUE -> musique(); case ENCEINTES -> enceintes(); default -> moi(); }
        if (SonYoutube.question() != null && !plusTard) { g.nextStratum(); zones.clear(); curseurs.clear(); r(0, 0, imageWidth, imageHeight, 0x90000000); Question.dessiner(g, minecraft, carte(), sx, sy, true); }
    }
    /** Un clic à côté de la question la laisse pour plus tard : elle reste dans le coin du jeu. */
    private boolean plusTard;
    private Question.Carte carte() { return Question.milieu(minecraft, leftPos, topPos, imageWidth, imageHeight); }
    private void etatCourt(int apres) {
        int p = t.getIntOr("panne", 0), c; Component m; if (p != 0) { m = mot("panne." + p); c = p == 1 ? TEXT_DIM : ROUGE; } else if (!oui("vocal")) { m = mot("jukebox.sans_vocal"); c = ROUGE; } else if (!t.contains("pt")) { m = mot("jukebox.vide"); c = TEXT_DIM; } else if (oui("charge")) { m = mot("jukebox.charge"); c = CYAN; } else { m = mot(oui("joue") ? "jukebox.lecture" : "jukebox.pause"); c = oui("joue") ? VERT : AMBER; }
        int l = Math.min(font.width(m), 288 - apres), x = 292 - l; court(x, 4, l, m, c); r(x - 7, 6, x - 3, 10, c); finTitre = 58;
    }

    // --- la musique et sa file
    private void musique() {
        boolean peut = oui("peut"), piste = t.contains("pt"), joue = oui("joue"); boite(8, 20, 164, 44, NUIT); String avis = t.getStringOr("avis", ""); if (envoye != null && t.getIntOr("reponses", 0) != reponses) { if (avis.startsWith("jukebox.refus.") && adresse.getValue().isEmpty()) adresse.setValue(envoye); envoye = null; }      // refusé : le texte revient, rien à recoller
        var dit = avis.isEmpty() ? List.<net.minecraft.util.FormattedCharSequence>of() : font.split(mot(avis), 154); boolean entier = dit.size() > 1, sansMusique = oui("vocal") && t.contains("musiques") && t.getIntOr("musiques", 0) == 0;
        if (piste && !entier) { boolean libre = oui("pl"); int max = 154; if (libre) { Component m = mot("jukebox.libre"); int l = font.width(m) + 6; r(168 - l, 23, 168, 34, VERT); r(169 - l, 24, 167, 33, PANEL_INSET); t(171 - l, 25, m, VERT); max -= l + 4; } court(13, 25, max, Component.literal(t.getStringOr("pt", "")), BLANC); if (avis.isEmpty()) { int s = t.getIntOr("ps", 0); boolean sans = s == 3 && !MaMusique.voir(t.getLongOr("cle", 0)) || s == 3 && !SonYoutube.POSSIBLE, sourd = s != 3 && !VOCAL; int pret = s == 3 ? SonYoutube.preparation(t.getLongOr("cle", 0)) : -2; if (sourd && sur(8, 20, 164, 44)) g.setTooltipForNextFrame(font, font.split(mot("jukebox.sourd.aide"), 200), sx, sy); court(13, 37, 154, sourd ? mot("jukebox.sourd") : SonYoutube.question() != null ? mot("jukebox.video.attend") : sans ? mot("jukebox.video.sans") : pret == -1 ? mot("jukebox.video.prepare") : pret >= 0 ? mot("jukebox.video.telecharge", pret) : mot("jukebox.par", t.getStringOr("pp", "")), sans || sourd ? AMBER : TEXT_DIM); if (sans && sur(8, 20, 164, 44)) g.setTooltipForNextFrame(font, font.split(mot(SonYoutube.POSSIBLE ? "jukebox.video.sans.aide" : "jukebox.moi.youtube.sans"), 200), sx, sy); } }
        else if (avis.isEmpty()) { int y = sansMusique ? 25 : 28; if (sansMusique && sur(8, 20, 164, 44)) g.setTooltipForNextFrame(font, font.split(mot("jukebox.dossier"), 200), sx, sy); for (var l : font.split(mot(!oui("vocal") ? "jukebox.sans_vocal.aide" : sansMusique ? "jukebox.vide.serveur" : peut ? "jukebox.vide.aide" : "jukebox.vide.invite"), 152)) { g.text(font, l, leftPos + 13, topPos + y, TEXT_DIM, false); y += 10; if (y > 55) break; } }
        // Une raison longue prend tout le cadre, six secondes : le joueur doit pouvoir la lire en entier.
        if (!avis.isEmpty()) { int c = avis.equals("jukebox.jam.garde") ? VERT : ROUGE, y = entier ? 25 : piste ? 37 : 28; for (var l : dit) { if (y > 55) break; g.text(font, l, leftPos + 13, topPos + y, c, false); y += 10; } }
        long i = System.nanoTime() / 60_000_000L; if (niveauLu == 0 || i - niveauLu > 39) niveauLu = i - 1; for (; niveauLu < i; niveauLu++) { System.arraycopy(niveaux, 1, niveaux, 0, 38); niveaux[38] = joue ? MaMusique.force(t.getLongOr("cle", 0)) : 0; } if (piste && !entier) for (int k = 0; k < 39; k++) { int h = 1 + Math.round(11 * Math.min(1, (float) Math.sqrt(niveaux[k]))); r(12 + 4 * k, 61 - h, 15 + 4 * k, 61, 0xFF7A5A1C); }
        int d = t.getIntOr("pd", 0), pos = t.getIntOr("pos", 0); r(10, 69, 172, 72, CASE); if (piste) { boolean direct = oui("pdirect") || t.getIntOr("ps", 0) == 1; r(10, 69, 10 + (direct ? 162 : d > 0 ? Math.min(162, 162 * pos / d) : 0), 72, direct ? CYAN : AMBER); t(10, 76, temps(pos), TEXT_DIM); if (direct) droite(172, 76, mot("jukebox.direct"), CYAN); else if (d > 0) droite(172, 76, temps(d), TEXT_DIM); }
        int n = t.getIntOr("n", 0); boolean a = peut && (piste || n > 0); bouton(10, 87, 50, mot(joue ? "jukebox.b.pause" : "jukebox.b.lecture"), a, AMBER, a ? () -> geste(0, joue ? 0 : 1) : null); bouton(64, 87, 54, mot("jukebox.b.suivant"), false, AMBER, a ? () -> geste(1, 0) : null); bouton(122, 87, 50, mot("jukebox.b.couper"), false, AMBER, a ? () -> geste(2, 0) : null); if (sur(122, 87, 50, 16)) g.setTooltipForNextFrame(font, mot("jukebox.b.couper.aide"), sx, sy);
        curseur(0, 10, 109, 162, mot("jukebox.volume"), t.getIntOr("volume", 70), 0, 100, "%", peut ? v -> geste(3, v) : null); curseur(1, 10, 134, 162, mot("aspi.portee"), t.getIntOr("portee", 40), t.getIntOr("min", 8), t.getIntOr("max", 100), "", peut ? v -> geste(4, v) : null);
        boite(8, 162, 226, 18, CASE); if (!peut) court(14, 167, 214, mot("jukebox.verrouille"), TEXT_DIM); else if (sur(8, 162, 226, 18) && !adresse.isFocused()) g.setTooltipForNextFrame(font, font.split(mot((oui("sites") ? "jukebox.titre.aide" : "jukebox.titre.sans_site") + (oui("youtube") ? ".youtube" : "")), 200), sx, sy); bouton(238, 163, 54, mot("jukebox.b.ajouter"), peut && !adresse.getValue().isBlank(), AMBER, peut ? this::ajouter : null);
        boite(182, 20, 110, 104, PANEL_INSET); Component f = mot("jukebox.file"), q = mot("jukebox.musiques"); int lf = font.width(f), lq = font.width(q); t(188, 25, f, liste ? sur(186, 22, lf + 4, 13) ? BLANC : TEXT_DIM : AMBER); t(287 - lq, 25, q, liste ? AMBER : sur(285 - lq, 22, lq + 4, 13) ? BLANC : TEXT_DIM); zone(186, 22, lf + 4, 13, () -> { liste = false; defile = 0; }); zone(285 - lq, 22, lq + 4, 13, () -> { liste = true; defile = 0; demandee = 0; });
        if (liste) { long s = System.nanoTime(); if (demandee == 0 || musiques == null && s - demandee > 2_000_000_000L) { demandee = s; texte(JukeboxEnvois.CATALOGUE, ""); } } int total = liste ? musiques == null ? 0 : musiques.size() : n; defile = Mth.clamp(defile, 0, Math.max(0, total - LIGNES));
        if (total == 0) { boolean aucune = liste && musiques != null; int y = aucune ? 44 : 58; if (aucune && sur(182, 37, 110, 87)) g.setTooltipForNextFrame(font, font.split(mot("jukebox.dossier"), 200), sx, sy); for (var l : font.split(mot(liste ? musiques == null ? "etat.attente" : "jukebox.musiques.aucune" : "jukebox.file.vide"), 96)) { g.text(font, l, leftPos + 189, topPos + y, TEXT_DIM, false); y += 10; } }
        for (int k = 0; k < Math.min(LIGNES, total); k++) { int e = defile + k, y = 37 + 21 * k;
            if (liste) { var l = musiques.get(e); boolean radio = l.ref().startsWith("r:"); rang(y, Component.literal(l.titre()), radio ? mot("jukebox.direct") : l.libre() ? mot("jukebox.libre") : l.duree() > 0 ? temps(l.duree()) : mot("jukebox.serveur"), radio ? CYAN : l.libre() ? VERT : TEXT_DIM, mot("jukebox.b.ajouter"), peut ? () -> texte(JukeboxEnvois.MUSIQUE, l.ref()) : null); }
            else { int s = t.getIntOr("f" + e + "s", 0), h = t.getIntOr("f" + e + "h", 0); boolean libre = oui("f" + e + "l"); String par = t.getStringOr("f" + e + "p", ""); rang(y, Component.literal(t.getStringOr("f" + e + "t", "")), mot("jukebox.par", par), s == 1 ? CYAN : libre ? VERT : TEXT_DIM, mot("jukebox.retirer"), peut && (oui("equipage") || par.equals(minecraft.player.getGameProfile().name())) ? () -> geste(6, h) : null); }
        }
        if (total > LIGNES) { int h = Math.max(8, 84 * LIGNES / total), y = 37 + (84 - h) * defile / (total - LIGNES); r(289, 37, 291, 121, CASE); r(289, y, 291, y + h, EDGE_LIGHT); }
        t(182, 128, mot("jukebox.verrou"), TEXT_DIM); int v = t.getIntOr("verrou", 1); int[] vx = {182, 210, 264}, vl = {26, 52, 28}; for (int k = 0; k < 3; k++) { int e = k; bouton(vx[k], 139, vl[k], mot("jukebox.verrou." + k), v == k, AMBER, oui("chef") ? () -> geste(5, e) : null); if (sur(vx[k], 139, vl[k], 16)) g.setTooltipForNextFrame(font, mot("jukebox.verrou." + k + ".aide"), sx, sy); }
    }
    private void rang(int y, Component nom, Component sous, int c, Component aide, Runnable clic) { boolean ici = clic != null && sur(186, y, 102, 19); r(186, y, 288, y + 19, ici ? SOMBRE : CASE); r(186, y, 188, y + 19, c); court(192, y + 1, 94, nom, BLANC); court(192, y + 10, 94, ici ? aide : sous, ici ? AMBER : c); if (clic != null) zone(186, y, 102, 19, clic); }
    private void curseur(int id, int x, int y, int l, Component nom, int v, int min, int max, String unite, IntConsumer fin) {
        if (tenu != null && tenu.id == id) v = valeur; else if (montree == id) { if (v == valeur || System.nanoTime() - lache > 1_500_000_000L) montree = -1; else v = valeur; }
        t(x, y, nom, TEXT_DIM); droite(x + l, y, unite.isEmpty() ? mot("blocs", v) : Component.literal(v + " %"), AMBER); int xp = x + (max <= min ? l : Math.round(l * (v - min) / (float) (max - min))); r(x, y + 14, x + l, y + 17, CASE); r(x, y + 14, xp, y + 17, fin == null ? TEXT_DIM : AMBER); r(xp - 3, y + 10, xp + 3, y + 21, tenu != null && tenu.id == id ? AMBER : fin == null ? TEXT_DIM : BLANC); if (fin != null) curseurs.add(new Curseur(id, x, y + 9, l, min, max, fin));
    }

    // --- les enceintes, sur le vrai vaisseau vu de dessus
    private void enceintes() {
        int n = t.getIntOr("e", 0); boite(8, 20, 164, 162, NUIT); Silhouette v = vaisseau(); BlockPos ici = BlockPos.of(t.getLongOr("ici", 0)); int[][] ou = new int[n + 1][];
        if (v != null) { if (peint == 0 || peintPour != 9) { peint = 1; peintPour = 9; v.peindre((x, y, c, d) -> c == 0 ? 0 : v.bord(x, y) ? 0xFF8E9397 : melange(c, NUIT, .55F)); } v.dessiner(g, leftPos + 33, topPos + 22); for (int i = 0; i <= n; i++) { int[] q = v.ou.apply(i < n ? BlockPos.of(t.getLongOr("eo" + i, 0)) : ici); ou[i] = new int[] {33 + q[0], 22 + q[1]}; } }
        else { int loin = 6; for (int i = 0; i < n; i++) { BlockPos q = BlockPos.of(t.getLongOr("eo" + i, 0)); loin = Math.max(loin, Math.max(Math.abs(q.getX() - ici.getX()), Math.abs(q.getZ() - ici.getZ()))); } for (int i = 0; i <= n; i++) { BlockPos q = i < n ? BlockPos.of(t.getLongOr("eo" + i, 0)) : ici; ou[i] = new int[] {90 + (q.getX() - ici.getX()) * 58 / loin, 92 + (q.getZ() - ici.getZ()) * 58 / loin}; } }
        boolean joue = oui("joue") && t.contains("pt") && t.getIntOr("panne", 0) == 0; int[] teinte = {TEXT_DIM, CYAN, AMBER, ROUGE};
        for (int i = 0; i <= n; i++) { int s = i < n ? Mth.clamp(t.getIntOr("ee" + i, 0), 0, 3) : 1, c = i < n ? teinte[s] : BLANC, x = ou[i][0], y = ou[i][1]; if (i < n ? s == 2 : joue) for (int a = 0; a < 28; a++) { float w = a * Mth.TWO_PI / 28; int px = Math.round(x + 9 * Mth.cos(w)), py = Math.round(y + 9 * Mth.sin(w)); r(px, py, px + 1, py + 1, c); } r(x - 3, y - 4, x + 3, y + 4, c); r(x - 1, y - 2, x + 1, y + 2, NUIT); if (sur(x - 4, y - 5, 8, 10)) g.setTooltipForNextFrame(font, i < n ? nom(i) : title, sx, sy); }
        court(14, 169, 152, mot(n == 0 ? "jukebox.enceintes.aucune" : "jukebox.enceintes.aide"), CYAN); defile = Mth.clamp(defile, 0, Math.max(0, n - LIGNES));
        for (int k = 0; k < Math.min(LIGNES, n); k++) { int e = defile + k, y = 20 + 24 * k, s = Mth.clamp(t.getIntOr("ee" + e, 0), 0, 3); boolean peut = oui("equipage"), sur = peut && sur(182, y, 110, 21); r(182, y, 292, y + 21, sur ? SOMBRE : CASE); r(182, y, 184, y + 21, teinte[s]); court(189, y + 2, 100, nom(e), BLANC); court(189, y + 12, 100, sur ? mot(s == 0 ? "sono.hp.allumer" : "sono.hp.couper") : mot("jukebox.enceinte." + s), sur ? AMBER : teinte[s]); if (peut) zone(182, y, 110, 21, () -> geste(7, Long.hashCode(t.getLongOr("eo" + e, 0)))); }
        if (n == 0) { int y = 40; for (var l : font.split(mot("jukebox.enceintes.poser"), 108)) { g.text(font, l, leftPos + 184, topPos + y, TEXT_DIM, false); y += 10; } }
        t(182, 120, mot("jukebox.son"), TEXT_DIM); boolean q = oui("equipage"), et = oui("etouffe"), vi = oui("vide"); regle(131, mot("jukebox.etouffe"), et, mot("jukebox.etouffe.aide"), q ? () -> geste(8, et ? 0 : 1) : null); regle(145, mot("jukebox.muet"), vi, mot(oui("videImpose") ? "impose" : "jukebox.muet.aide"), q && !oui("videImpose") ? () -> geste(9, vi ? 0 : 1) : null);
        ligne(182, 162, 110, mot("aspi.portee"), mot("blocs", t.getIntOr("portee", 40)), AMBER); ligne(182, 174, 110, mot("energie"), kw(t.getIntOr("kw", 0)), CYAN);
    }
    private Component nom(int i) { String s = t.getStringOr("en" + i, ""); return s.isEmpty() ? mot("jukebox.enceinte.numero", i + 1) : Component.literal(s); }
    private void regle(int y, Component m, boolean on, Component aide, Runnable clic) { bascule(182, y, 266, m, on, VERT, false, clic); if (sur(182, y, 108, 11)) g.setTooltipForNextFrame(font, font.split(aide, 190), sx, sy); }

    // --- ce joueur seul : rien n'est envoyé au serveur
    private void moi() {
        MaMusique.Choix c = MaMusique.choix(); long cle = t.getLongOr("cle", 0); boolean coupe = c.coupes.contains(cle); curseur(2, 10, 23, 280, mot("jukebox.moi.volume"), c.volume, 0, 100, "%", v -> { c.volume = v; MaMusique.garder(); });
        boite(8, 50, 284, 44, 0xFF2A2418); bascule(14, 53, 262, mot("jukebox.moi.streamer").withColor(AMBER & 0xFFFFFF), c.streamer, VERT, false, () -> { c.streamer = !c.streamer; MaMusique.garder(); }); court(14, 68, 272, mot("jukebox.moi.streamer.1"), BLANC); court(14, 80, 272, mot("jukebox.moi.streamer.2"), TEXT_DIM);
        bascule(10, 99, 262, mot("jukebox.moi.baisse"), c.baisse, VERT, false, () -> { c.baisse = !c.baisse; MaMusique.garder(); }); bouton(10, 127, 280, mot(coupe ? "jukebox.moi.remettre" : "jukebox.moi.coupe", Question.touche()), coupe, AMBER, () -> { if (!c.coupes.remove(cle)) c.coupes.add(cle); MaMusique.garder(); }); boolean peut = SonYoutube.POSSIBLE; boolean video = c.youtube && c.telecharger != 2 && peut; bascule(10, 113, 262, mot("jukebox.moi.youtube"), video, VERT, !peut, peut ? () -> { c.youtube = !video; if (c.youtube && c.telecharger == 2) c.telecharger = 0; MaMusique.garder(); } : null); if (sur(10, 113, 280, 12)) g.setTooltipForNextFrame(font, font.split(mot(peut ? "jukebox.moi.youtube.aide" : "jukebox.moi.youtube.sans"), 230), sx, sy);
        court(10, 147, 280, mot("jukebox.moi.aide"), TEXT_DIM);
        r(10, 158, 290, 159, TRAIT); String jam = Adresses.jam(t.getStringOr("jam", "")); court(10, 167, 188, mot(jam == null ? "jukebox.jam.aucun" : "jukebox.jam"), TEXT_DIM); bouton(204, 164, 86, mot("jukebox.jam.ouvrir"), jam != null, AMBER, jam == null ? null : () -> ConfirmLinkScreen.confirmLinkNow(this, jam, false));
    }

    // --- souris et clavier
    private void glisser(double mx) { valeur = Mth.clamp(tenu.min + (int) Math.round((mx - leftPos - tenu.x) / tenu.l * (tenu.max - tenu.min)), tenu.min, tenu.max); if (tenu.id == 2) MaMusique.choix().volume = valeur; }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean deux) {
        if (SonYoutube.question() != null && !plusTard) { if (e.button() == 0 && !Question.clic(minecraft, carte(), e.x(), e.y())) plusTard = !inArea(carte().x() - leftPos, carte().y() - topPos, Question.L, carte().h(), e.x(), e.y()); return true; }
        if (adresse.visible) { boolean ici = inArea(8, 162, 226, 18, e.x(), e.y()); if (ici) { if (e.button() == 1) adresse.setValue(""); setFocused(adresse); adresse.setFocused(true); return true; } if (adresse.isFocused()) { adresse.setFocused(false); setFocused(null); } }
        if (e.button() == 0) for (Curseur c : curseurs) if (inArea(c.x - 3, c.y, c.l + 6, 13, e.x(), e.y())) { tenu = c; glisser(e.x()); return true; } return super.mouseClicked(e, deux);
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (tenu == null) return super.mouseDragged(e, dx, dy); glisser(e.x()); return true; }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (tenu == null) return super.mouseReleased(e); montree = tenu.id; lache = System.nanoTime(); tenu.fin.accept(valeur); tenu = null; return true; }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { if (page == MUSIQUE && inArea(182, 20, 110, 104, x, y) || page == ENCEINTES && inArea(182, 20, 110, 97, x, y)) { defile = Math.max(0, defile - (int) Math.signum(dy)); return true; } return super.mouseScrolled(x, y, dx, dy); }
    @Override public boolean keyPressed(KeyEvent e) { if (adresse.isFocused() && !e.isEscape()) { if (e.isConfirmation()) ajouter(); else adresse.keyPressed(e); return true; } return super.keyPressed(e); }
}
