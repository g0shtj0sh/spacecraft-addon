package fr.scaddons.utilities.client;

import com.spacecraft.client.screen.SEScreen;
import fr.scaddons.utilities.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.*;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;

/** Les écrans des six modules, d'après les maquettes validées (modeles/ecrans). Tout est dessiné par code ; ce qui est affiché vient du serveur. */
public class Ecran extends SEScreen<ModuleMenu> {
    static final int CASE = 0xFF181B1F, TRAIT = 0xFF434A53, BLANC = 0xFFE8ECEF, NUIT = 0xFF122436, CYAN = 0xFF7FD4EE, VERT = 0xFF7BE58C, ROUGE = 0xFFE0563F, GLACE = 0xFF7DF0D2, BLEU = 0xFF49B4FF, PALE = 0xFFBDE6FF, SOMBRE = 0xFF262B31;
    /** Ce qui se clique, refait à chaque image. */
    private record Zone(int x, int y, int l, int h, Runnable clic) { }
    final List<Zone> zones = new ArrayList<>(); GuiGraphicsExtractor g; int sx, sy, sourisX, sourisY; boolean bouge; /* la souris arrive au centre, sur « Couper » : aucune bulle avant qu'elle bouge */ CompoundTag t = new CompoundTag(); long image;
    Silhouette vaisseau; long vaisseauLu, peint; int peintPour;
    // stockage
    EditBox cherche; int famille, tri, rangee; boolean glisse; ModuleMenu.Contenu vu; List<StockageEntite.Ligne> montrees = List.of(); String vuTexte = ""; int vuFamille, vuTri; final long[] sommes = new long[6];
    // aspirateur
    int portee = -1; boolean choix; final float[] voix = new float[40]; long voixLue; int choixRangee; List<ItemStack> choisir = List.of();

    public Ecran(ModuleMenu m, Inventory inv, Component titre) { super(m, inv, titre, m.sorte == ModuleMenu.Sorte.STOCKAGE ? 330 : 300, m.sorte == ModuleMenu.Sorte.STOCKAGE ? 208 : 172); titleLabelX = 8; titleLabelY = 4; }
    Ecran(ModuleMenu m, Inventory inv, Component titre, int l, int h) { super(m, inv, titre, l, h); titleLabelX = 8; titleLabelY = 4; }
    void pageJukebox() { }
    @Override protected int inventoryLabelY() { return -100; }
    @Override protected boolean hasPlayerInventory() { return false; }
    @Override protected void init() {
        super.init(); if (menu.sorte != ModuleMenu.Sorte.STOCKAGE) return; String avant = cherche == null ? "" : cherche.getValue(); cherche = new EditBox(font, leftPos + 13, topPos + 24, 150, 10, mot("chercher")); cherche.setBordered(false); cherche.setMaxLength(40); cherche.setTextColor(BLANC); cherche.setHint(mot("chercher").withColor(TEXT_DIM & 0xFFFFFF)); cherche.setValue(avant); addRenderableWidget(cherche);
    }

    // --- mots et gestes
    static net.minecraft.network.chat.MutableComponent mot(String cle, Object... a) { return Component.translatable("gui." + Utilities.ID + "." + cle, a); }
    void geste(int quoi, int a, ItemStack o) { ClientPlayNetworking.send(new ModuleMenu.Geste(menu.containerId, (byte) quoi, a, o)); }
    void geste(int quoi, int a) { geste(quoi, a, ItemStack.EMPTY); }
    boolean sur(int x, int y, int l, int h) { return inArea(x, y, l, h, sx, sy); }
    void zone(int x, int y, int l, int h, Runnable r) { zones.add(new Zone(x, y, l, h, r)); }

    // --- traits, repère du panneau
    void r(int x0, int y0, int x1, int y1, int c) { if (x1 > x0 && y1 > y0) g.fill(leftPos + x0, topPos + y0, leftPos + x1, topPos + y1, c); }
    void cadre(int x, int y, int l, int h, int c) { r(x, y, x + l, y + 1, c); r(x, y + h - 1, x + l, y + h, c); r(x, y + 1, x + 1, y + h - 1, c); r(x + l - 1, y + 1, x + l, y + h - 1, c); }
    void boite(int x, int y, int l, int h, int c) { r(x, y, x + l, y + h, c); cadre(x, y, l, h, TRAIT); }
    void t(int x, int y, Component m, int c) { g.text(font, m, leftPos + x, topPos + y, c, false); }
    void t(int x, int y, String m, int c) { g.text(font, m, leftPos + x, topPos + y, c, false); }
    /** Coupé avec « … » s'il est trop long, et entier au survol. */
    void court(int x, int y, int max, Component m, int c) { String s = m.getString(); if (font.width(s) <= max) { t(x, y, m, c); return; } t(x, y, font.plainSubstrByWidth(s, max - font.width("…")) + "…", c); if (sur(x, y, max, 9)) g.setTooltipForNextFrame(font, m, sx, sy); }
    void droite(int x, int y, Component m, int c) { t(x - font.width(m), y, m, c); }
    void grand(int x, int y, int k, Component m, int c) { var p = g.pose(); p.pushMatrix(); p.translate(leftPos + x, topPos + y); p.scale(k, k); g.text(font, m, 0, 0, c, false); p.popMatrix(); }
    void ligne(int x, int y, int l, Component a, Component b, int c) { t(x, y, a, TEXT_DIM); court(Math.max(x + font.width(a) + 4, x + l - font.width(b)), y, l - font.width(a) - 4, b, c); }
    void jauge(int x, int y, int l, double v, int c, int n) { r(x, y, x + l, y + 9, TRAIT); r(x + 1, y + 1, x + l - 1, y + 8, CASE); for (int i = 0; i < n; i++) r(x + 2 + i * (l - 3) / n, y + 2, x + 1 + (i + 1) * (l - 3) / n, y + 7, i < v * n - 1e-6 ? c : SOMBRE); }
    void bouton(int x, int y, int l, Component m, boolean on, int c, Runnable clic) {
        boolean s = clic != null && sur(x, y, l, 16); r(x, y, x + l, y + 16, on ? c : s ? AMBER_DIM : TRAIT); r(x + 1, y + 1, x + l - 1, y + 15, on && c == AMBER ? 0xFF3A3322 : s ? 0xFF3E464E : 0xFF343B42); t(x + (l - font.width(m)) / 2, y + 4, m, on ? c : clic == null ? TRAIT : TEXT_DIM); if (clic != null) zone(x, y, l, 16, clic);
    }
    void bascule(int x, int y, int xq, Component m, boolean on, int c, boolean impose, Runnable clic) {
        t(x, y + 2, m, impose ? TEXT_DIM : BLANC); r(xq, y, xq + 24, y + 11, TRAIT); r(xq + 1, y + 1, xq + 23, y + 10, on ? 0xFF1E3A28 : CASE); r(xq + (on ? 13 : 2), y + 2, xq + (on ? 22 : 11), y + 9, impose ? TEXT_DIM : on ? c : TEXT_DIM);
        if (impose) { if (sur(x, y, xq + 24 - x, 11)) g.setTooltipForNextFrame(font, mot("impose"), sx, sy); } else zone(x, y, xq + 24 - x, 11, clic);
    }
    static Component kw(int k) { return Component.literal(k >= 1000 ? String.format(Locale.FRENCH, "%.1f MW", k / 1000.0) : k + " kW"); }
    static Component duree(int s) { return s >= 60 ? mot("minutes", s / 60, String.format(Locale.ROOT, "%02d", s % 60)) : mot("secondes", s); }
    static int melange(int a, int b, float k) { int r = 0xFF000000; for (int d = 0; d < 24; d += 8) r |= Math.round((a >> d & 255) * (1 - k) + (b >> d & 255) * k) << d; return r; }

    // --- cadre commun
    @Override protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) { }
    @Override protected void extractPanelContents(GuiGraphicsExtractor gg, int mx, int my) {
        g = gg; if (image == 0) { sourisX = mx; sourisY = my; } bouge |= mx != sourisX || my != sourisY; sx = bouge ? mx : -999; sy = bouge ? my : -999; zones.clear(); if (menu.infos != null) t = menu.infos; image++;
        cadre(0, 0, imageWidth, imageHeight, EDGE_LIGHT); r(1, 1, imageWidth - 1, imageHeight - 1, PANEL); r(1, 1, imageWidth - 1, 15, PANEL_INSET); r(1, 15, imageWidth - 1, 16, AMBER_DIM); r(1, 1, 3, 15, AMBER); if (menu.sorte == ModuleMenu.Sorte.STOCKAGE) for (var c : menu.slots) slotFrame(g, leftPos + c.x, topPos + c.y);
        if (menu.infos == null) { etat(mot("etat.attente"), TEXT_DIM); titre(); return; }
        switch (menu.sorte) { case CAMOUFLAGE -> camouflage(); case BOUCLIER -> bouclier(); case CHAMP -> champ(); case STOCKAGE -> stockage(); case ASPIRATEUR -> aspirateur(); case SONO -> sono(); case JUKEBOX -> pageJukebox(); }
        titre();
    }
    int finTitre = 0;
    void titre() { court(8, 4, finTitre - 14, title, AMBER); }
    void etat(Component m, int c) { int x = imageWidth - 8 - font.width(m); t(x, 4, m, c); r(x - 7, 6, x - 3, 10, c); finTitre = x - 7; }
    /** Vrai si la machine ne peut pas marcher : l'état dit pourquoi. */
    boolean enPanne() { int p = t.getIntOr("panne", 0); if (p == 0) return false; etat(mot("panne." + p), p == 1 ? TEXT_DIM : ROUGE); return true; }
    Silhouette vaisseau() { long n = System.nanoTime(); if (vaisseauLu == 0 || n - vaisseauLu > 5_000_000_000L) { vaisseauLu = n; vaisseau = Silhouette.de(Effets.vaisseau(t.getIntOr("vaisseau", -1))); peint = 0; } return vaisseau; }
    void pasDeVaisseau() { int y = 86; for (var l : font.split(mot("sans_vaisseau"), 100)) { g.text(font, l, leftPos + 8 + (116 - font.width(l)) / 2, topPos + y, TEXT_DIM, false); y += 10; } }

    // --- camouflage
    void camouflage() {
        boolean cache = t.getBooleanOr("cache", false); int s = t.getIntOr("reserve", 0), max = Math.max(1, t.getIntOr("max", 1)); int blocs = t.getIntOr("blocs", -1); if (!enPanne()) etat(mot(cache ? "camo.cache" : s < max ? "camo.recharge" : "camo.pret"), cache ? GLACE : s < max ? CYAN : VERT);
        boite(8, 22, 116, 142, NUIT); for (int k = 0; k < 26; k++) { int x = 12 + k * 47 % 108, y = 26 + k * 31 % 134; r(x, y, x + 1 + k % 2, y + 1, 0xFF4E6B80); }
        Silhouette v = vaisseau(); if (v == null) pasDeVaisseau(); else { int pour = cache ? 1 : 2; if (peint == 0 || peintPour != pour) { peint = 1; peintPour = pour; v.peindre((x, y, c, d) -> c == 0 ? 0 : v.bord(x, y) ? cache ? GLACE : melange(NUIT, GLACE, .6F) : cache ? (x + y) % 6 == 0 ? melange(NUIT, GLACE, .2F) : 0 : melange(c, NUIT, .35F)); } v.dessiner(g, leftPos + 9, topPos + 23); }
        t(134, 24, mot("reserve"), TEXT_DIM); grand(134, 36, 2, duree(s), GLACE); jauge(134, 58, 158, s / (double) max, GLACE, 20); ligne(134, 74, 158, mot("energie"), kw(t.getIntOr("kw", 0)), CYAN); ligne(134, 86, 158, mot("camo.coque"), blocs < 0 ? mot("aucune") : mot("blocs", String.format(Locale.FRENCH, "%,d", blocs)), BLANC); r(134, 98, 292, 99, TRAIT);
        bascule(134, 104, 266, mot("camo.tir"), t.getBooleanOr("tir", true), GLACE, t.getBooleanOr("tirImpose", false), () -> geste(1, t.getBooleanOr("tir", true) ? 0 : 1)); bascule(134, 118, 266, mot("camo.touche"), t.getBooleanOr("touche", true), GLACE, t.getBooleanOr("toucheImpose", false), () -> geste(2, t.getBooleanOr("touche", true) ? 0 : 1));
        boolean peut = cache || blocs >= 0 && s >= 5 && t.getIntOr("panne", 0) == 0; bouton(134, 138, 158, mot(cache ? "camo.montrer" : "camo.cacher"), peut, GLACE, peut ? () -> geste(0, cache ? 0 : 1) : null); if (!peut && blocs >= 0 && t.getIntOr("panne", 0) == 0 && sur(134, 138, 158, 16)) g.setTooltipForNextFrame(font, mot("camo.trop_tot"), sx, sy);
    }

    // --- bouclier
    static int couleur(int etat) { return switch (etat) { case BouclierEntite.CHOC -> PALE; case BouclierEntite.FAIBLE, BouclierEntite.ROMPU -> ROUGE; case BouclierEntite.HORS_LIGNE, BouclierEntite.COUPE -> 0xFF8D97A1; default -> BLEU; }; }
    void bouclier() {
        int e = t.getIntOr("etat", BouclierEntite.HORS_LIGNE), part = t.getIntOr("part", 0), s = t.getIntOr("s", 0), mode = t.getIntOr("mode", 0), cote = t.getIntOr("cote", -1), c = couleur(e); if (!enPanne()) etat(mot(t.getBooleanOr("autre", false) ? "bouclier.autre" : "bouclier.etat." + e), t.getBooleanOr("autre", false) ? AMBER : e == BouclierEntite.PLEIN ? BLEU : c);
        boite(8, 22, 116, 142, NUIT); Silhouette v = vaisseau(); boolean leve = e != BouclierEntite.ROMPU && e != BouclierEntite.HORS_LIGNE && e != BouclierEntite.COUPE && e != BouclierEntite.VEILLE;
        if (v == null) pasDeVaisseau(); else {
            int pour = e * 16 + cote; if (peint == 0 || peintPour != pour) { peint = 1; peintPour = pour; int ix = cote == 2 ? v.droite : cote == 3 ? v.gauche : 57, iy = cote == 0 ? v.haut : cote == 1 ? v.bas : 70; boolean choc = cote >= 0 && cote < 4 && e != BouclierEntite.PLEIN;
                v.peindre((x, y, k, d) -> { if (k != 0) return melange(k, NUIT, .35F); double i = choc ? Math.hypot(x - ix, y - iy) : 99; if (d >= 8 && d < 11) return leve ? i < 20 ? 0xFFEAF7FF : d < 9.5 ? c : melange(NUIT, c, .45F) : (x + y) % 6 < 2 && d < 9.5 ? melange(NUIT, c, .45F) : 0; return leve && d > 2 && d < 8 && (x + y) % 3 == 0 && i < 28 ? melange(NUIT, c, .55F) : 0; }); }
            v.dessiner(g, leftPos + 9, topPos + 23);
        }
        t(134, 24, mot("bouclier.integrite"), TEXT_DIM); grand(134, 36, 3, Component.literal(part + " %"), c); jauge(134, 66, 158, part / 100.0, c, 20);
        ligne(134, 82, 158, mot("bouclier.choc"), cote < 0 ? mot("aucun") : mot("bouclier.perte", mot("cote." + Proue.COTES[Mth.clamp(cote, 0, 5)]), t.getIntOr("perte", 0)), cote < 0 ? BLANC : AMBER);
        ligne(134, 94, 158, mot("bouclier.recharge"), e == BouclierEntite.ROMPU ? mot("bouclier.retour", s) : e == BouclierEntite.HORS_LIGNE || e == BouclierEntite.COUPE ? mot("aucune") : s <= 0 ? mot("bouclier.pleine") : mot("bouclier.pleine_dans", duree(s)), BLANC); ligne(134, 106, 158, mot("energie"), kw(t.getIntOr("kw", 0)), CYAN);
        r(134, 118, 292, 119, TRAIT); t(134, 125, mot("bouclier.declenchement"), TEXT_DIM); int x = 134; int[] l = {58, 50, 44}; for (int i = 0; i < 3; i++) { int k = i; bouton(x, 136, l[i], mot("bouclier.mode." + i), mode == i, AMBER, () -> geste(0, k)); if (sur(x, 136, l[i], 16)) g.setTooltipForNextFrame(font, font.split(mot("bouclier.mode." + i + ".aide"), 190), sx, sy); x += l[i] + 3; }
    }

    // --- champ de force
    void champ() {
        boolean allume = t.getBooleanOr("allume", false); int l = t.getIntOr("l", 0), h = t.getIntOr("h", 0), air = t.getIntOr("air", -100), rails = t.getIntOr("rails", 0), voulus = t.getIntOr("voulus", 0), passe = t.getIntOr("passe", 15); if (!enPanne()) etat(mot(l == 0 ? "champ.sans_cadre" : allume ? air < 0 ? "champ.tendu" : "champ.etanche" : "champ.demarre"), l == 0 ? AMBER : allume ? VERT : CYAN);
        boite(8, 22, 140, 100, NUIT);
        if (l > 0) { float k = Math.min(112F / (l + 2), 84F / (h + 2)); int w = Math.round(k * (l + 2)), z = Math.round(k * (h + 2)), e = Mth.clamp(Math.round(k), 3, 8), x0 = 78 - w / 2, y0 = 72 - z / 2, x1 = x0 + w, y1 = y0 + z; double n = System.nanoTime() / 1e9 % 1000;
            if (allume) for (int y = y0 + e; y < y1 - e; y += 2) for (int x = x0 + e; x < x1 - e; x += 2) { double d = Math.hypot(x - 90, y - 70); r(x, y, Math.min(x + 2, x1 - e), Math.min(y + 2, y1 - e), melange(NUIT, CYAN, (float) (.22 + .30 * (.5 + .5 * Math.sin(d * .5 - n * 2)) * Math.exp(-d / 34)))); }
            for (int[] a : new int[][] {{x0, y0, x1, y0 + e}, {x0, y1 - e, x1, y1}, {x0, y0, x0 + e, y1}, {x1 - e, y0, x1, y1}}) r(a[0], a[1], a[2], a[3], 0xFFC9CDCE); if (allume) cadre(x0 + e, y0 + e, w - 2 * e, z - 2 * e, CYAN); for (int[] a : new int[][] {{x0, y0}, {x1 - e, y0}, {x0, y1 - e}, {x1 - e, y1 - e}}) r(a[0] - 1, a[1] - 1, a[0] + e + 1, a[1] + e + 1, AMBER);
            t(12, 126, mot("champ.ouverture", l, h), BLANC);
        } else { int y = 56; for (var q : font.split(mot("champ.aide"), 124)) { g.text(font, q, leftPos + 8 + (140 - font.width(q)) / 2, topPos + y, TEXT_DIM, false); y += 10; } t(12, 126, mot("champ.ouverture_aucune"), TEXT_DIM); }
        ligne(12, 138, 132, mot("energie"), kw(t.getIntOr("kw", 0)), CYAN); ligne(12, 150, 132, mot("champ.rails"), Component.literal(rails + " / " + voulus), voulus > 0 && rails == voulus ? VERT : AMBER);
        t(158, 24, mot("champ.air"), TEXT_DIM); if (air < 0) { t(158, 38, mot("champ.air_aucun"), AMBER); jauge(158, 56, 134, 0, CYAN, 18); } else { grand(158, 36, 2, Component.literal(air + " %"), CYAN); jauge(158, 56, 134, air / 100.0, CYAN, 18); } r(158, 72, 292, 73, TRAIT); t(158, 78, mot("champ.passe"), TEXT_DIM);
        for (int i = 0; i < 4; i++) { int b = 1 << i; bascule(158, 90 + 13 * i, 266, mot("champ.passe." + i), (passe & b) != 0, VERT, false, () -> geste(1, passe ^ b)); if (sur(158, 90 + 13 * i, 100, 11)) g.setTooltipForNextFrame(font, font.split(mot("champ.passe." + i + ".aide"), 190), sx, sy); }
        boolean coupe = t.getIntOr("panne", 0) == 1; bouton(158, 148, 134, mot(coupe ? "champ.allumer" : "champ.couper"), true, coupe ? VERT : ROUGE, () -> geste(0, coupe ? 1 : 0));
    }

    // --- stockage
    static final String[] FAMILLES = {"tout", "minerais", "lingots", "pieces", "outils", "blocs"}; static final int[] TEINTES = {0xFFFFB000, 0xFFB96328, CYAN, VERT, BLANC, 0xFF8D97A1};
    static int famille(ItemStack s) {
        String n = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(); if (n.startsWith("raw_") && !(s.getItem() instanceof BlockItem) || n.endsWith("_ore") || n.equals("ice") || n.equals("coal") || n.equals("stone") || n.equals("gravel")) return 1; if (n.endsWith("_ingot") || n.endsWith("_powder") || n.endsWith("_wafer")) return 2;
        if (s.getItem() instanceof BlockItem) return 5; return s.getMaxStackSize() == 1 || s.has(DataComponents.MAX_DAMAGE) || s.has(DataComponents.TOOL) ? 4 : 3;
    }
    static String nombre(long n) { return n < 1000 ? "" + n : n < 10_000 ? String.format(Locale.FRENCH, "%.1fk", Math.floor(n / 100.0) / 10) : n < 1_000_000 ? n / 1000 + "k" : n / 1_000_000 + "M"; }
    void trier() {
        ModuleMenu.Contenu c = menu.contenu; String q = cherche.getValue().trim().toLowerCase(Locale.ROOT); if (c == vu && q.equals(vuTexte) && famille == vuFamille && tri == vuTri) return; boolean garde = q.equals(vuTexte) && famille == vuFamille && tri == vuTri; vu = c; vuTexte = q; vuFamille = famille; vuTri = tri; if (!garde) rangee = 0; Arrays.fill(sommes, 0); if (c == null) return;
        List<StockageEntite.Ligne> l = new ArrayList<>(); for (var x : c.lignes()) { int f = famille(x.modele()); sommes[0] += x.nombre(); sommes[f] += x.nombre(); if ((famille == 0 || famille == f) && (q.isEmpty() || x.modele().getHoverName().getString().toLowerCase(Locale.ROOT).contains(q) || BuiltInRegistries.ITEM.getKey(x.modele().getItem()).toString().contains(q))) l.add(x); }
        if (tri == 1) l.sort(Comparator.comparing(x -> x.modele().getHoverName().getString(), String.CASE_INSENSITIVE_ORDER)); montrees = l; rangee = Mth.clamp(rangee, 0, Math.max(0, rangees() - 6));
    }
    int rangees() { return (montrees.size() + 8) / 9; }
    void stockage() {
        trier(); ModuleMenu.Contenu c = menu.contenu; int n = c == null ? 0 : c.conteneurs(); if (!enPanne()) etat(n == 0 ? mot("stock.aucun") : n == 1 ? mot("stock.un") : mot("stock.relies", n), n == 0 ? AMBER : VERT);
        for (int k = 0; k < 6; k++) { int y = 40 + 19 * k, f = k; boolean on = famille == k; r(8, y, 74, y + 17, on ? 0xFF3A3322 : sur(8, y, 66, 17) ? 0xFF2A2F35 : PANEL_INSET); r(8, y, 10, y + 17, TEINTES[k]); t(14, y + 1, mot("stock." + FAMILLES[k]), on ? AMBER : BLANC); t(14, y + 9, String.format(Locale.FRENCH, "%,d", sommes[k]), TEXT_DIM); zone(8, y, 66, 17, () -> famille = f); }
        boite(8, 20, 160, 15, CASE); bouton(172, 20, 74, mot(tri == 0 ? "stock.tri.quantite" : "stock.tri.nom"), true, AMBER, () -> tri ^= 1); boolean tient = !menu.getCarried().isEmpty();
        for (int j = 0; j < 6; j++) for (int i = 0; i < 9; i++) {
            int k = (rangee + j) * 9 + i, x = 79 + 18 * i, y = 40 + 18 * j; boolean s = sur(x, y, 18, 18); r(x, y, x + 18, y + 18, s ? AMBER : TRAIT); r(x + 1, y + 1, x + 17, y + 17, CASE); if (k >= montrees.size()) continue; var l = montrees.get(k); g.fakeItem(l.modele(), leftPos + x + 1, topPos + y + 1); petit(x + 17, y + 11, nombre(l.nombre())); if (s && !tient) g.setTooltipForNextFrame(font, l.modele(), sx, sy);
        }
        zone(79, 40, 162, 108, null); r(243, 40, 246, 148, CASE); int total = Math.max(6, rangees()), h = Math.max(10, 108 * 6 / total), y = 40 + (108 - h) * rangee / Math.max(1, total - 6); r(243, y, 246, y + h, glisse ? AMBER : EDGE_LIGHT); t(254, 24, mot("stock.moi"), AMBER);
        if (n > 0 && montrees.isEmpty() && !vuTexte.isEmpty()) { Component m = mot("stock.rien"); r(100, 86, 220, 102, PANEL_INSET); t(160 - font.width(m) / 2, 90, m, TEXT_DIM); }
        boite(8, 156, 238, 44, PANEL_INSET); int pc = c == null || c.cases() == 0 ? 0 : (int) Math.ceil(100.0 * c.prises() / c.cases()); t(14, 161, mot("stock.place"), TEXT_DIM); droite(240, 161, Component.literal(pc + " %"), pc >= 95 ? ROUGE : pc >= 80 ? AMBER : CYAN); jauge(14, 171, 226, pc / 100.0, pc >= 95 ? ROUGE : pc >= 80 ? AMBER : CYAN, 30);
        Component acces = mot(t.getIntOr("acces", 0) == 0 ? "stock.acces.tous" : "stock.acces.equipage"); t(14, 186, acces, BLANC); int xa = 22 + font.width(acces); court(xa, 186, 240 - xa, mot(tient ? "stock.aide.poser" : "stock.aide"), TEXT_DIM);
    }
    /** Le nombre en petit, au-dessus de l'objet, comme sur la maquette. */
    void petit(int xd, int y, String n) { g.nextStratum(); var p = g.pose(); p.pushMatrix(); p.translate(leftPos + xd, topPos + y); p.scale(2 / 3F, 2 / 3F); g.text(font, n, -font.width(n), 0, 0xFFFFFFFF, true); p.popMatrix(); }

    // --- aspirateur
    void aspirateur() {
        int k = t.getIntOr("tri", 0), max = Math.max(1, t.getIntOr("max", 9)), dite = t.getIntOr("portee", 6), p = portee >= 0 ? portee : dite; if (portee >= 0 && !glisse && portee == dite) portee = -1; int[] liste = t.getIntArray("liste").orElse(new int[0]); boolean marche = !enPanne(); if (marche) etat(mot("aspi.marche"), VERT);
        t(10, 22, mot("aspi.ramasser"), TEXT_DIM); int[] xs = {10, 57, 128}, ls = {44, 68, 44}; for (int i = 0; i < 3; i++) { int f = i; bouton(xs[i], 32, ls[i], mot("aspi.tri." + i), k == i, AMBER, () -> geste(0, f)); }
        for (int i = 0; i < 18; i++) { int x = 10 + 18 * (i % 9), y = 53 + 18 * (i / 9), n = i; boolean s = !choix && sur(x, y, 18, 18); r(x, y, x + 18, y + 18, s ? AMBER : TRAIT); r(x + 1, y + 1, x + 17, y + 17, CASE); if (i < liste.length) { ItemStack o = new ItemStack(BuiltInRegistries.ITEM.byId(liste[i])); if (k == 0) g.fakeItem(o, leftPos + x + 1, topPos + y + 1); else g.fakeItem(o, leftPos + x + 1, topPos + y + 1); if (s) g.setTooltipForNextFrame(font, List.of(o.getHoverName(), mot("aspi.retirer").withColor(0x8D97A1)), Optional.empty(), sx, sy); if (!choix) zone(x, y, 18, 18, () -> geste(3, n)); }
            else if (!choix) { if (s) g.setTooltipForNextFrame(font, mot("aspi.ajouter"), sx, sy); zone(x, y, 18, 18, this::ouvrirChoix); } }
        if (k == 0) { g.nextStratum(); r(10, 53, 172, 89, 0xA02B3036); }
        t(10, 96, mot("aspi.portee"), TEXT_DIM); droite(172, 96, mot("blocs", p), AMBER); int xp = 10 + (max == 1 ? 162 : 162 * (p - 1) / (max - 1)); r(10, 110, 172, 113, CASE); r(10, 110, xp, 113, AMBER); r(xp - 3, 106, xp + 3, 117, glisse ? AMBER : BLANC); for (int i = 0; i < max; i++) { int x = 10 + (max == 1 ? 0 : 162 * i / (max - 1)); r(x, 118, x + 1, 121, EDGE_LIGHT); }
        int n = t.getIntOr("conteneurs", 0); t(10, 126, mot("aspi.range"), TEXT_DIM); court(10, 137, 162, n == 0 ? mot("aspi.range.rien") : mot("aspi.range.soute"), n == 0 ? AMBER : BLANC); ligne(10, 152, 162, mot("aspi.heure"), mot("objets", String.format(Locale.FRENCH, "%,d", t.getIntOr("heure", 0))), CYAN);
        boite(182, 22, 110, 142, PANEL_INSET); t(188, 27, mot("aspi.bouches"), AMBER); int m = t.getIntOr("bouches", 0), ok = 0; for (int i = 0; i < m; i++) if (t.getIntOr("e" + i, 0) > 0) ok++; droite(286, 27, Component.literal(ok + " / " + m), TEXT_DIM); rangee = Mth.clamp(rangee, 0, Math.max(0, m - 4));
        if (m == 0) { int y = 60; for (var l : font.split(mot("aspi.sans_bouche"), 96)) { g.text(font, l, leftPos + 190, topPos + y, TEXT_DIM, false); y += 10; } }
        for (int i = 0; i < Math.min(4, m); i++) { int q = rangee + i, y = 40 + 30 * i, e = Mth.clamp(t.getIntOr("e" + q, 0), 0, 3), c = new int[] {TEXT_DIM, CYAN, VERT, ROUGE}[e]; r(186, y, 288, y + 27, CASE); r(186, y, 188, y + 27, c); String nom = t.getStringOr("n" + q, ""); court(192, y + 4, 92, nom.isEmpty() ? mot("aspi.bouche", q + 1) : Component.literal(nom), BLANC); court(192, y + 15, 92, mot("aspi.bouche.etat." + e), c); }
        if (m > 4) { int h = 118 * 4 / m, y = 40 + (118 - h) * rangee / (m - 4); r(289, 40, 291, 158, CASE); r(289, y, 291, y + h, EDGE_LIGHT); }
        if (choix) choisir();
    }
    /** À choisir : d'abord ce que le joueur porte, puis tous les objets de SpaceCraft. */
    void ouvrirChoix() {
        LinkedHashSet<Item> l = new LinkedHashSet<>(); Inventory inv = minecraft.player.getInventory(); for (int i = 0; i < 36; i++) if (!inv.getItem(i).isEmpty()) l.add(inv.getItem(i).getItem()); for (Item i : BuiltInRegistries.ITEM) if (BuiltInRegistries.ITEM.getKey(i).getNamespace().equals("spacecraft") && !(i instanceof BlockItem)) l.add(i);
        for (int i : t.getIntArray("liste").orElse(new int[0])) l.remove(BuiltInRegistries.ITEM.byId(i)); choisir = l.stream().map(ItemStack::new).toList(); choixRangee = 0; choix = true;
    }
    void choisir() {
        g.nextStratum(); zones.clear(); r(6, 50, 178, 168, EDGE_DARK); cadre(6, 50, 172, 118, AMBER_DIM); r(7, 51, 177, 167, PANEL); t(11, 55, mot("aspi.choisir"), AMBER); droite(172, 55, Component.literal("x"), sur(164, 53, 12, 12) ? AMBER : TEXT_DIM); zone(164, 53, 12, 12, () -> choix = false);
        int total = (choisir.size() + 8) / 9; choixRangee = Mth.clamp(choixRangee, 0, Math.max(0, total - 5)); for (int i = 0; i < 45; i++) { int k = choixRangee * 9 + i, x = 10 + 18 * (i % 9), y = 68 + 18 * (i / 9); if (k >= choisir.size()) break; ItemStack o = choisir.get(k); boolean s = sur(x, y, 18, 18); r(x, y, x + 18, y + 18, s ? AMBER : TRAIT); r(x + 1, y + 1, x + 17, y + 17, CASE); g.fakeItem(o, leftPos + x + 1, topPos + y + 1); if (s) g.setTooltipForNextFrame(font, o, sx, sy); zone(x, y, 18, 18, () -> { geste(2, 0, o); choix = false; }); }
        if (total > 5) { int h = 90 * 5 / total, y = 68 + (90 - h) * choixRangee / (total - 5); r(173, 68, 175, 158, CASE); r(173, y, 175, y + h, EDGE_LIGHT); }
    }
    /** Station de la Sono : voix, portée, effet de mégaphone, sons, haut-parleurs. */
    void sono() {
        boolean marche = !enPanne(), vocal = t.getBooleanOr("vocal", false), groupe = t.getBooleanOr("groupe", false), son = t.getBooleanOr("son", false); String qui = t.getStringOr("porteur", ""); int max = maxi(), dite = t.getIntOr("portee", 300), p = portee >= 0 ? portee : dite, force = t.getIntOr("force", 0), n = t.getIntOr("n", 0); if (portee >= 0 && !glisse && portee == dite) portee = -1;
        if (marche) { if (groupe) etat(mot("sono.muet"), ROUGE); else if (!qui.isEmpty() || son) etat(mot(qui.isEmpty() ? "sono.sonne" : "sono.parle"), AMBER); else etat(mot("sono.prete"), VERT); }
        long i50 = System.nanoTime() / 50_000_000L; if (voixLue == 0 || i50 - voixLue > 40) voixLue = i50 - 1; for (; voixLue < i50; voixLue++) { System.arraycopy(voix, 1, voix, 0, 39); voix[39] = force <= 0 ? 0 : Math.min(1, force / 100F * (.55F + .75F * minecraft.level.getRandom().nextFloat())); }
        boite(8, 20, 164, 28, NUIT); Component avis = !vocal ? mot("sono.sans_vocal") : groupe ? mot("sono.groupe") : marche && qui.isEmpty() && !son ? mot("sono.aide") : null;
        if (avis != null) { var l = font.split(avis, 154); int y = 34 - 5 * Math.min(2, l.size()); for (int i = 0; i < Math.min(2, l.size()); i++, y += 10) g.text(font, l.get(i), leftPos + 13, topPos + y, vocal && !groupe ? TEXT_DIM : ROUGE, false); }
        else for (int i = 0; i < 40; i++) { int h = 1 + Math.round(10 * (son && qui.isEmpty() ? Math.abs(Mth.sin((i50 * 2 + i * 3) * .13F)) : voix[i])), x = 11 + 4 * i; r(x, 34 - h, x + 2, 34 + h, AMBER); }
        ligne(10, 52, 162, mot("sono.micro"), qui.isEmpty() ? mot("sono.libre") : Component.literal(qui), qui.isEmpty() ? TEXT_DIM : BLANC);
        t(10, 64, mot("aspi.portee"), TEXT_DIM); droite(172, 64, mot("blocs", p), AMBER); int xp = 10 + (max == SonoEntite.PORTEE_MIN ? 162 : 162 * (p - SonoEntite.PORTEE_MIN) / (max - SonoEntite.PORTEE_MIN)); r(10, 79, 172, 82, CASE); r(10, 79, xp, 82, AMBER); r(xp - 3, 75, xp + 3, 86, glisse ? AMBER : BLANC);
        t(10, 91, mot("sono.voix"), TEXT_DIM); int e = t.getIntOr("effet", 2); for (int i = 0; i < SonoEntite.EFFETS; i++) { int f = i; bouton(new int[] {10, 57, 104}[i], 101, new int[] {44, 44, 68}[i], mot("sono.voix." + i), e == i, AMBER, () -> geste(1, f)); if (sur(new int[] {10, 57, 104}[i], 101, new int[] {44, 44, 68}[i], 16)) g.setTooltipForNextFrame(font, mot("sono.voix." + i + ".aide"), sx, sy); }
        int attend = t.getIntOr("attend", 0); boolean ok = marche && attend == 0 && n > 0; t(10, 121, mot("sono.sons"), TEXT_DIM); if (attend > 0) droite(172, 121, duree(attend), TEXT_DIM); for (int i = 0; i < 3; i++) { int f = i; bouton(10 + 55 * i, 131, 52, mot("sono.son." + i), false, AMBER, ok ? () -> geste(2, f) : null); }
        ligne(10, 154, 162, mot("energie"), kw(t.getIntOr("kw", 0)), CYAN);
        boite(182, 20, 110, 144, PANEL_INSET); t(188, 26, mot("sono.hp"), AMBER); int prets = 0; for (int i = 0; i < n; i++) { int s = t.getIntOr("e" + i, 0); if (s == 1 || s == 2) prets++; } droite(286, 26, Component.literal(prets + "/" + n), TEXT_DIM); rangee = Mth.clamp(rangee, 0, Math.max(0, n - 4));
        if (n == 0) { int y = 60; for (var l : font.split(mot("sono.sans_hp"), 96)) { g.text(font, l, leftPos + 190, topPos + y, TEXT_DIM, false); y += 10; } }
        for (int i = 0; i < Math.min(4, n); i++) {
            int q = rangee + i, y = 40 + 30 * i, s = Mth.clamp(t.getIntOr("e" + q, 0), 0, 3), c = new int[] {TEXT_DIM, CYAN, AMBER, ROUGE}[s]; boolean ici = sur(186, y, 102, 27); r(186, y, 288, y + 27, ici ? SOMBRE : CASE); r(186, y, 188, y + 27, c); String nom = t.getStringOr("n" + q, "");
            court(192, y + 4, 92, nom.isEmpty() ? mot("sono.hp.numero", q + 1) : Component.literal(nom), BLANC); court(192, y + 15, 92, mot("sono.hp.etat." + s), c); if (ici) g.setTooltipForNextFrame(font, mot(s == 0 ? "sono.hp.allumer" : "sono.hp.couper"), sx, sy); zone(186, y, 102, 27, () -> geste(3, q));
        }
        if (n > 4) { int h = 118 * 4 / n, y = 40 + (118 - h) * rangee / (n - 4); r(289, 40, 291, 158, CASE); r(289, y, 291, y + h, EDGE_LIGHT); }
    }
    int maxi() { return Math.max(SonoEntite.PORTEE_MIN, t.getIntOr("max", 500)); }
    void portee(double mx) { if (menu.sorte == ModuleMenu.Sorte.SONO) { int a = SonoEntite.PORTEE_MIN, b = maxi(); portee = Mth.clamp(a + 10 * (int) Math.round((mx - leftPos - 10) / 162 * (b - a) / 10), a, b); return; } int max = Math.max(1, t.getIntOr("max", 9)); portee = Mth.clamp(1 + (int) Math.round((mx - leftPos - 10) / 162 * (max - 1)), 1, max); }

    // --- souris et clavier
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean deux) {
        if (menu.sorte == ModuleMenu.Sorte.STOCKAGE) {
            if (cherche.isFocused() && !inArea(8, 20, 160, 15, e.x(), e.y())) { cherche.setFocused(false); setFocused(null); }
            if (inArea(8, 20, 160, 15, e.x(), e.y())) { if (e.button() == 1) cherche.setValue(""); setFocused(cherche); cherche.setFocused(true); return true; }
            if (inArea(79, 40, 162, 108, e.x(), e.y())) {
                if (!menu.getCarried().isEmpty()) { geste(1, 0); return true; } int k = (rangee + (int) (e.y() - topPos - 40) / 18) * 9 + (int) (e.x() - leftPos - 79) / 18;
                if (k < montrees.size() && e.button() <= 1) { var l = montrees.get(k); geste(0, e.hasShiftDown() ? l.modele().getMaxStackSize() : e.button() == 1 ? Math.max(1, (int) Math.min(l.nombre(), l.modele().getMaxStackSize()) / 2) : 1, l.modele()); clic(); } return true;
            }
            if (inArea(241, 40, 8, 108, e.x(), e.y())) { glisse = true; defiler(e.y()); return true; }
        }
        if (menu.sorte == ModuleMenu.Sorte.ASPIRATEUR && !choix && e.button() == 0 && inArea(8, 104, 168, 15, e.x(), e.y())) { glisse = true; portee(e.x()); return true; }
        if (menu.sorte == ModuleMenu.Sorte.SONO && e.button() == 0 && inArea(8, 73, 168, 15, e.x(), e.y())) { glisse = true; portee(e.x()); return true; }
        if (e.button() == 0) for (Zone z : List.copyOf(zones)) if (z.clic != null && inArea(z.x, z.y, z.l, z.h, e.x(), e.y())) { clic(); z.clic.run(); return true; }
        return super.mouseClicked(e, deux);
    }
    void clic() { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1)); }
    void defiler(double y) { int m = Math.max(0, rangees() - 6); rangee = Mth.clamp((int) Math.round((y - topPos - 45) / 98 * m), 0, m); }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (!glisse) return super.mouseDragged(e, dx, dy); if (menu.sorte == ModuleMenu.Sorte.STOCKAGE) defiler(e.y()); else portee(e.x()); return true; }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (!glisse) return super.mouseReleased(e); glisse = false; if (portee >= 0) { if (menu.sorte == ModuleMenu.Sorte.ASPIRATEUR) geste(1, portee); else if (menu.sorte == ModuleMenu.Sorte.SONO) geste(0, portee); } return true; }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int d = -(int) Math.signum(dy); if (menu.sorte == ModuleMenu.Sorte.STOCKAGE && inArea(79, 40, 170, 108, x, y)) { rangee = Mth.clamp(rangee + d, 0, Math.max(0, rangees() - 6)); return true; } if (menu.sorte == ModuleMenu.Sorte.ASPIRATEUR) { if (choix) choixRangee += d; else rangee += d; return true; } if (menu.sorte == ModuleMenu.Sorte.SONO) { rangee += d; return true; } return super.mouseScrolled(x, y, dx, dy);
    }
    /** Échap ferme d'abord le choix ; en écrivant, la touche de l'inventaire ne ferme pas l'écran. */
    @Override public boolean keyPressed(KeyEvent e) { if (choix && e.isEscape()) { choix = false; return true; } if (cherche != null && cherche.isFocused() && !e.isEscape()) { cherche.keyPressed(e); return true; } return super.keyPressed(e); }
}
