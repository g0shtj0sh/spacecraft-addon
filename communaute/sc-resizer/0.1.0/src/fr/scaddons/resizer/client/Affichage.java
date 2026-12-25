package fr.scaddons.resizer.client;

import fr.scaddons.resizer.Forme;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Tout ce qui s'écrit par-dessus le jeu : flèches, règle, ancienne taille, refus, panneau. Même dessin que la maquette v2. */
final class Affichage {
    static final int[] COULEURS = {0xFF4FB8FF, 0xFF7BE065, 0xFFCF9BFF};
    private static final int ROUGE = 0xFFFF5B4A, AMBRE = 0xFFFFB000, AMBRE_SOMBRE = 0xFF7A5A12, NOIR = 0xFF0C1016, CLAIR = 0xFFDCE1E6, GRIS = 0xFF8D97A1,
        FOND = 0xE62B3036, CREUX = 0xE6171B20, BORD = 0xFF59616B, FOND_REFUS = 0xE66E1D18;
    private static final String[] NOMS = {"length", "height", "width"};
    private static final int COTES = 12;

    private Affichage() {}

    // --- Géométrie des flèches ---

    /** Départ de la flèche sur le bord qu'elle déplace, et son sens, dans le repère de la pièce. */
    private static double[][] ancre(Cible c, int axe) {
        int[] t = ModeTaille.taille(c.forme());
        double l = t[0], h = t[1], w = t[2];
        boolean non = c.retourne()[axe], coin = c.forme() == Forme.COIN;
        double[] p = switch (axe) {
            case 0 -> non ? new double[] {coin ? w * .3 : w / 2, coin ? h * .3 : h / 2, 0} : new double[] {coin ? 0 : w / 2, .06, l};
            case 1 -> non ? new double[] {coin ? w * .3 : w / 2, 0, l * .3} : new double[] {coin ? 0 : w / 2, h, 0};
            default -> new double[] {non ? 0 : w, coin && !non ? 0 : h * .35, coin && !non ? 0 : l * .3};
        };
        double s = non ? -1 : 1;
        return new double[][] {p, {axe == 2 ? s : 0, axe == 1 ? s : 0, axe == 0 ? s : 0}};
    }

    private static Repere repere(Cible c) {
        return c.repere(ModeTaille.taille(c.forme()), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    /** Valeur de l'axe au point le plus proche du regard ; infinie si le regard file dans l'axe (vers l'horizon = au plus grand). */
    static double surAxe(int axe) {
        Cible c = ModeTaille.fige;
        double[][] a = ancre(c, axe);
        Repere r = repere(c);
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        Vec3 u = r.direction(a[1]), v = new Vec3(camera.forwardVector()), e = r.monde(a[0]).subtract(camera.position());
        double uv = u.dot(v), d = 1 - uv * uv;
        // Point du regard le plus proche de l'axe : s'il est derrière nous ou presque à l'infini, la flèche est au bout de sa course.
        if (d < 1e-3 || e.dot(v) - uv * e.dot(u) <= 0) return uv > 0 ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
        return ModeTaille.taille(c.forme())[axe] + (uv * e.dot(v) - e.dot(u)) / d;
    }

    // --- Une image ---

    static void dessiner(GuiGraphicsExtractor g, DeltaTracker temps) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player.isSpectator()) return;
        ModeTaille.image(mc);
        Cible c = ModeTaille.fige;
        if (c == null) {
            invite(mc, g);
            return;
        }
        Dessin2D d = new Dessin2D(mc, g);
        Repere r = repere(c);
        viser(d, c, r);
        int axe = ModeTaille.axe();
        List<Integer> possibles = axe < 0 ? List.of() : ModeTaille.possibles(mc, axe);
        if (axe >= 0) aides(d, c, r, axe, possibles);
        List<Etiquette> textes = new ArrayList<>();
        for (int a = 0; a < 3; a++) if (a != axe) fleche(d, c, r, a, false, axe < 0 ? textes : null);
        if (axe >= 0) {
            fleche(d, c, r, axe, true, null);
            chiffres(d, c, r, axe, possibles, textes);
        }
        d.rendre(g);
        for (Etiquette e : textes) e.ecrire(mc.font, g, d);
        panneau(mc, g, c);
    }

    private static double taille(Dessin2D d, Vec3 p, boolean actif) {
        return d.oeil.distanceTo(p) * (actif ? .26 : .2) / d.zoom;
    }

    /** Flèche sous la croix : la plus proche du centre, un peu collante pour ne pas la perdre en bougeant. */
    private static void viser(Dessin2D d, Cible c, Repere r) {
        if (ModeTaille.enTirant()) return;
        int mieux = -1;
        float loin = d.haut * .035F;
        for (int a = 0; a < 3; a++) {
            double[][] f = ancre(c, a);
            Vec3 bas = r.monde(f[0]), u = r.direction(f[1]);
            float[] p = d.point(bas), q = d.point(bas.add(u.scale(taille(d, bas, false) * 1.1 + .1)));
            if (p == null || q == null) continue;
            float x = q[0] - p[0], y = q[1] - p[1], cx = d.large / 2 - p[0], cy = d.haut / 2 - p[1], k = Math.clamp((cx * x + cy * y) / Math.max(1e-3F, x * x + y * y), 0, 1);
            float ecart = (float) Math.hypot(cx - k * x, cy - k * y) * (a == ModeTaille.survol ? .7F : 1);
            if (ecart < loin) {
                loin = ecart;
                mieux = a;
            }
        }
        ModeTaille.croix(mieux);
    }

    /** Une flèche en relief : tige et pointe, chacune cernée de noir. */
    private static void fleche(Dessin2D d, Cible c, Repere r, int axe, boolean actif, List<Etiquette> textes) {
        double[][] f = ancre(c, axe);
        Vec3 u = r.direction(f[1]), pied = r.monde(f[0]).add(u.scale(.1)), v = Math.abs(u.y) < .9 ? new Vec3(0, 1, 0).cross(u).normalize() : new Vec3(1, 0, 0).cross(u).normalize(), w = u.cross(v);
        double e = taille(d, pied, actif);
        int couleur = ModeTaille.refus != null && ModeTaille.refus.axe() == axe ? ROUGE : COULEURS[axe];
        boolean versNous = u.dot(d.oeil.subtract(pied)) > 0;
        for (int i = 0; i < 2; i++) {
            boolean pointe = versNous == (i == 1);
            tronc(d, pied, u, v, w, e, pointe ? .54 : 0, pointe ? .96 : .55, pointe ? .2 : .075, pointe ? 0 : .075, couleur);
        }
        if (textes == null) return;
        float[] a = d.point(pied), b = d.point(pied.add(u.scale(e)));
        if (a == null || b == null) return;
        float x = b[0] - a[0], y = b[1] - a[1], n = Math.max(1, (float) Math.hypot(x, y));
        textes.add(new Etiquette(Component.translatable("gui.sc_resizer." + NOMS[axe]).getString() + " " + ModeTaille.taille(c.forme())[axe], b[0] + x / n * 34, b[1] + y / n * 12, couleur, 1, true));
    }

    private static void tronc(Dessin2D d, Vec3 pied, Vec3 u, Vec3 v, Vec3 w, double e, double y0, double y1, double r0, double r1, int couleur) {
        double b = .038;
        // Le cerne : l'enveloppe à l'écran d'un volume un peu plus gros.
        List<float[]> tour = new ArrayList<>();
        for (int i = 0; i < COTES * 2; i++) {
            float[] q = d.point(anneau(pied, u, v, w, e, i / 2, i % 2 == 0 ? y0 - b : y1 + b, i % 2 == 0 ? r0 + b : r1 == 0 ? .012 : r1 + b));
            if (q == null) return;
            tour.add(q);
        }
        d.plat(NOIR, enveloppe(tour));
        Vec3 jour = d.oeil.subtract(pied).normalize().add(0, .8, 0).normalize();
        Vec3[] bas = new Vec3[COTES];
        for (int i = 0; i < COTES; i++) {
            Vec3 a0 = anneau(pied, u, v, w, e, i, y0, r0), a1 = anneau(pied, u, v, w, e, i + 1, y0, r0), b0 = anneau(pied, u, v, w, e, i, y1, r1), b1 = anneau(pied, u, v, w, e, i + 1, y1, r1);
            bas[i] = a0;
            double t = (i + .5) * Math.PI * 2 / COTES;
            Vec3 n = v.scale(Math.cos(t)).add(w.scale(Math.sin(t))).scale(y1 - y0).add(u.scale(r0 - r1)).normalize();
            if (n.dot(d.oeil.subtract(a0)) <= 0) continue;
            int teinte = ombre(couleur, .52 + .48 * Math.max(0, n.dot(jour)));
            if (r1 == 0) d.polygone(teinte, a0, a1, b0);
            else d.polygone(teinte, a0, a1, b1, b0);
        }
        if (u.dot(d.oeil.subtract(pied.add(u.scale(y0 * e)))) < 0) d.polygone(ombre(couleur, .6), bas);
        else if (r1 > 0) {
            Vec3[] haut = new Vec3[COTES];
            for (int i = 0; i < COTES; i++) haut[i] = anneau(pied, u, v, w, e, i, y1, r1);
            d.polygone(ombre(couleur, .8), haut);
        }
    }

    private static Vec3 anneau(Vec3 pied, Vec3 u, Vec3 v, Vec3 w, double e, int i, double y, double r) {
        double t = i * Math.PI * 2 / COTES;
        return pied.add(u.scale(y * e)).add(v.scale(Math.cos(t) * r * e)).add(w.scale(Math.sin(t) * r * e));
    }

    private static int ombre(int c, double k) {
        return c & 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k);
    }

    /** Enveloppe convexe de points de l'écran. */
    static List<float[]> enveloppe(List<float[]> p) {
        p.sort((a, b) -> a[0] != b[0] ? Float.compare(a[0], b[0]) : Float.compare(a[1], b[1]));
        List<float[]> r = new ArrayList<>();
        for (int passe = 0; passe < 2; passe++) {
            int debut = r.size();
            for (float[] q : passe == 0 ? p : p.reversed()) {
                while (r.size() >= debut + 2) {
                    float[] a = r.get(r.size() - 2), b = r.getLast();
                    if ((b[0] - a[0]) * (q[1] - a[1]) - (b[1] - a[1]) * (q[0] - a[0]) > 0) break;
                    r.removeLast();
                }
                r.add(q);
            }
            r.removeLast();
        }
        return r;
    }

    // --- Aides du réglage ---

    private static void contour(Dessin2D d, Repere r, Forme f, int[] t, int couleur) {
        Set<String> faits = new LinkedHashSet<>();
        for (double[][] face : Repere.faces(f, t[0], t[1], t[2])) for (int i = 0; i < face.length; i++) {
            double[] a = face[i], b = face[(i + 1) % face.length];
            if (faits.contains(Arrays.toString(b) + Arrays.toString(a)) || !faits.add(Arrays.toString(a) + Arrays.toString(b))) continue;
            d.trait(couleur, 1, r.monde(a), r.monde(b));
        }
    }

    private static void aides(Dessin2D d, Cible c, Repere r, int axe, List<Integer> possibles) {
        int[] t = ModeTaille.taille(c.forme());
        float instant = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        // Cases prises au pied de la pièce.
        for (int i = 0; i <= t[2]; i++) d.trait(0xB0FFB000, .75F, r.monde(new double[] {i, .01, 0}), r.monde(new double[] {i, .01, t[0]}));
        for (int k = 0; k <= t[0]; k++) d.trait(0xB0FFB000, .75F, r.monde(new double[] {0, .01, k}), r.monde(new double[] {t[2], .01, k}));
        if (ModeTaille.avant != null && !Arrays.equals(ModeTaille.avant, t)) contour(d, c.repere(ModeTaille.avant, instant), c.forme(), ModeTaille.avant, CLAIR);
        ModeTaille.Refus non = ModeTaille.refus;
        if (non != null && non.voulu() != null) {
            int[] v = non.voulu();
            // Une taille interdite n'a pas de pièce : on ne garde que son enveloppe, au même endroit.
            Repere q = enveloppe(c, v, instant);
            for (double[][] f : Repere.faces(c.forme(), v[0], v[1], v[2])) {
                Vec3[] p = new Vec3[f.length];
                for (int i = 0; i < p.length; i++) p[i] = q.monde(f[i]);
                d.polygone(0x2EFF5B4A, p);
            }
            contour(d, q, c.forme(), v, ROUGE);
            for (BlockPos b : non.gene()) bloc(d, r, b);
        }
        // Règle : un trait par bloc jusqu'à la limite, et une butée rouge.
        int max = possibles.getLast();
        d.trait(COULEURS[axe], 1.5F, r.monde(regle(c, t, axe, 0, 0)), r.monde(regle(c, t, axe, max, 0)));
        for (int i = 0; i <= max; i++) {
            double long_ = i == max ? .17 : i == t[axe] ? .15 : possibles.contains(i) ? .08 : .03;
            d.trait(i == max ? ROUGE : COULEURS[axe], i == max ? 2 : 1.5F, r.monde(regle(c, t, axe, i, -long_)), r.monde(regle(c, t, axe, i, long_)));
        }
    }

    /** Repère d'une taille refusée : même case fixe que la pièce, sans passer par Piece, qui la refuserait. */
    private static Repere enveloppe(Cible c, int[] v, float instant) {
        return new Repere(c.piece(new int[] {1, 1, 1}), c.origine(v), Repere.pose(c.vaisseau(), instant));
    }

    private static void bloc(Dessin2D d, Repere r, BlockPos b) {
        double e = .02;
        Vec3[] p = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            Vec3 g = new Vec3(b.getX() + ((i & 1) == 0 ? -e : 1 + e), b.getY() + ((i & 2) == 0 ? -e : 1 + e), b.getZ() + ((i & 4) == 0 ? -e : 1 + e));
            p[i] = r.pose() == null ? g : r.pose().toWorld(g);
        }
        for (int[] f : new int[][] {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}}) d.polygone(0x24FF5B4A, p[f[0]], p[f[1]], p[f[2]], p[f[3]]);
        for (int i = 0; i < 8; i++) for (int k = 1; k < 8; k <<= 1) if ((i & k) == 0) d.trait(ROUGE, 1, p[i], p[i | k]);
    }

    /** Point de la règle : graduation i, décalé de cote. Elle longe la pièce, du côté où elle grandit. */
    private static double[] regle(Cible c, int[] t, int axe, double i, double cote) {
        double e = c.forme() == Forme.ESCALIER ? .3 : .22, v = c.retourne()[axe] ? t[axe] - i : i;
        double bord = c.retourne()[2] ? -e + cote : t[2] + e + cote;
        return switch (axe) {
            case 0 -> new double[] {bord, 0, v};
            case 1 -> new double[] {bord, v, 0};
            default -> new double[] {v, 0, c.retourne()[0] ? -e - .35 + cote : t[0] + e + .35 + cote};
        };
    }

    private static void chiffres(Dessin2D d, Cible c, Repere r, int axe, List<Integer> possibles, List<Etiquette> textes) {
        int[] t = ModeTaille.taille(c.forme());
        float[] avant = null;
        for (int i : possibles.reversed()) {
            double cote = axe == 2 ? c.retourne()[0] ? -.37 : .37 : c.retourne()[2] ? -.3 : .3;
            float[] p = d.point(r.monde(regle(c, t, axe, i, cote)));
            if (p == null) continue;
            boolean vif = i == t[axe];
            // De loin, les chiffres se touchent : on n'écrit que ceux qui ont la place, et toujours la taille choisie.
            if (!vif && avant != null && Math.hypot(p[0] - avant[0], p[1] - avant[1]) < 10) continue;
            avant = p;
            textes.add(new Etiquette(Integer.toString(i), p[0], p[1], i == possibles.getLast() ? ROUGE : COULEURS[axe], vif ? 2 : 1, false));
        }
    }

    private record Etiquette(String texte, float x, float y, int couleur, float echelle, boolean fond) {
        void ecrire(Font f, GuiGraphicsExtractor g, Dessin2D d) {
            int n = f.width(texte);
            float cx = fond ? Math.clamp(x, n / 2F + 8, d.large - n / 2F - 8) : x, cy = fond ? Math.clamp(y, 10, d.haut - 70) : y;
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().scale(echelle, echelle);
            if (fond) {
                g.fill(-n / 2 - 5, -6, n - n / 2 + 4, 6, CREUX);
                g.fill(-n / 2 - 5, -6, -n / 2 - 4, 6, couleur);
            }
            g.text(f, texte, -n / 2, -4, couleur, true);
            g.pose().popMatrix();
        }
    }

    // --- Panneau ---

    /** Hors réglage : une seule ligne discrète, seulement avec une forme réglable en main. */
    private static void invite(Minecraft mc, GuiGraphicsExtractor g) {
        var b = mc.gui.screen() == null ? Cible.choisi(mc.player) : null;
        if (b == null) return;
        Forme f = fr.scaddons.resizer.Piece.forme(b);
        int[] t = ModeTaille.taille(f);
        String touche = Component.translatable("gui.sc_resizer.hint.open", ModeTaille.TOUCHE.getTranslatedKeyMessage()).getString();
        phrase(mc.font, g, t[0] + " × " + t[1] + " × " + t[2] + "  ·  " + touche, g.guiWidth() / 2, bas(g) - 15, false);
    }

    private static int bas(GuiGraphicsExtractor g) {
        return g.guiHeight() - 78;
    }

    private static void panneau(Minecraft mc, GuiGraphicsExtractor g, Cible c) {
        Font f = mc.font;
        int[] t = ModeTaille.taille(c.forme());
        ModeTaille.Bilan b = ModeTaille.bilan(c);
        int n = Forme.marches(t[1]);
        String gauche = c.forme() == Forme.ESCALIER ? Component.translatable("gui.sc_resizer.steps", n, Math.round(t[1] * 100F / n)).getString()
            : Component.translatable("gui.sc_resizer.angle", Math.round(Math.toDegrees(Math.atan2(t[1], t[0])))).getString();
        String acier = Component.translatable("gui.sc_resizer.steel", b.acier()).getString();
        String masse = Component.translatable("gui.sc_resizer.mass", NumberFormat.getIntegerInstance(Locale.FRANCE).format(Math.round(b.masse() / 10) * 10).replace('\u202f', ' ')).getString();
        // Le panneau s'élargit pour que les trois textes du bas ne se touchent jamais.
        int large = Math.max(222, f.width(gauche) + f.width(acier) + f.width(masse) + 34), haut = 50, x = g.guiWidth() / 2 - large / 2, axe = ModeTaille.axe();
        // Sur une petite fenêtre, le panneau couvrirait la croix : il passe en haut.
        int y = bas(g) - haut > g.guiHeight() / 2 + 24 ? bas(g) - haut : 22;
        ModeTaille.Refus non = ModeTaille.refus;
        g.fill(x, y, x + large, y + haut, FOND);
        g.outline(x - 1, y - 1, large + 2, haut + 2, BORD);
        g.fill(x, y, x + large, y + 12, CREUX);
        g.fill(x, y, x + 2, y + 12, AMBRE);
        g.fill(x, y + 12, x + large, y + 13, AMBRE_SOMBRE);
        g.text(f, c.bloc().getName(), x + 6, y + 2, AMBRE, false);
        Component titre = Component.translatable("gui.sc_resizer.title");
        if (f.width(titre) + f.width(c.bloc().getName()) + 16 < large) g.text(f, titre, x + large - 5 - f.width(titre), y + 2, GRIS, false);
        for (int a = 0; a < 3; a++) {
            int gx = x + 5 + a * ((large - 6) / 3);
            boolean rouge = non != null && non.axe() == a;
            if (a == axe) g.fill(gx - 2, y + 15, gx + 68, y + 35, 0x28FFFFFF);
            g.fill(gx, y + 16, gx + 2, y + 34, COULEURS[a]);
            g.pose().pushMatrix();
            g.pose().translate(gx + 5, y + 18);
            g.pose().scale(2, 2);
            g.text(f, Integer.toString(t[a]), 0, 0, rouge ? ROUGE : COULEURS[a], false);
            g.pose().popMatrix();
            g.text(f, Component.translatable("gui.sc_resizer." + NOMS[a]), gx + 19, y + 22, CLAIR, false);
        }
        g.fill(x + 5, y + 37, x + large - 5, y + 38, 0x40FFFFFF);
        g.text(f, gauche, x + 5, y + 40, CLAIR, false);
        g.text(f, acier, x + (large + f.width(gauche) - f.width(masse)) / 2 - f.width(acier) / 2, y + 40, CLAIR, false);
        g.text(f, masse, x + large - 5 - f.width(masse), y + 40, CLAIR, false);
        String avis = non != null ? non.texte().getString() : ModeTaille.enTirant() ? Component.translatable("gui.sc_resizer.hint.pull").getString()
            : axe >= 0 ? Component.translatable("gui.sc_resizer.hint.drag." + axe).getString() : Component.translatable("gui.sc_resizer.hint.aim", ModeTaille.TOUCHE.getTranslatedKeyMessage()).getString();
        phrase(f, g, avis, g.guiWidth() / 2, y - 16, non != null);
    }

    /** Une ligne sur fond sombre ; ce qui est entre crochets devient une touche. */
    private static void phrase(Font f, GuiGraphicsExtractor g, String texte, int cx, int y, boolean refus) {
        List<String> morceaux = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[[^\\]]+\\]|[^\\[]+").matcher(texte);
        while (m.find()) morceaux.add(m.group());
        int n = 0;
        for (String s : morceaux) n += touche(s) ? f.width(s.substring(1, s.length() - 1)) + 6 : f.width(s);
        int x = cx - n / 2;
        g.fill(x - 5, y, x + n + 5, y + 13, refus ? FOND_REFUS : FOND);
        g.outline(x - 6, y - 1, n + 12, 15, refus ? ROUGE : BORD);
        for (String s : morceaux) {
            if (touche(s)) {
                String nom = s.substring(1, s.length() - 1);
                int l = f.width(nom) + 6;
                g.outline(x, y + 1, l, 11, GRIS);
                g.text(f, nom, x + 3, y + 3, CLAIR, false);
                x += l;
            } else {
                g.text(f, s, x, y + 3, refus ? 0xFFFFFFFF : CLAIR, false);
                x += f.width(s);
            }
        }
    }

    private static boolean touche(String s) {
        return s.startsWith("[");
    }
}
