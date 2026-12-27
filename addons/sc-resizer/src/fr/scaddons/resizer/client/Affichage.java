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

/** Tout ce qui s'écrit par-dessus le jeu : flèches, règle, ancienne taille, refus, panneau. Discret (0.1.2) : flèches fines, chiffres seuls, un bandeau au-dessus de la barre d'objets. */
final class Affichage {
    static final int[] COULEURS = {0xFF4FB8FF, 0xFF7BE065, 0xFFCF9BFF};
    private static final int ROUGE = 0xFFFF5B4A, NOIR = 0x900C1016, CLAIR = 0xFFDCE1E6, GRIS = 0xFFA3ACB5,
        FOND = 0x9012161B, FOND_REFUS = 0xB06E1D18;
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
        for (int a = 0; a < 3; a++) if (a != axe) fleche(d, c, r, a, false, textes);
        if (axe >= 0) {
            fleche(d, c, r, axe, true, textes);
            chiffres(d, c, r, axe, possibles, textes);
        }
        d.rendre(g);
        for (Etiquette e : textes) e.ecrire(mc.font, g, d);
        panneau(mc, g, c);
    }

    private static double taille(Dessin2D d, Vec3 p, boolean actif) {
        return d.oeil.distanceTo(p) * (actif ? .14 : .1) / d.zoom;
    }

    /** Zone à viser : deux fois plus longue que la flèche dessinée, pour rester aussi facile à attraper. */
    private static double zone(Dessin2D d, Vec3 p) {
        return d.oeil.distanceTo(p) * .2 / d.zoom;
    }

    /** Flèche sous la croix : la plus proche du centre, un peu collante pour ne pas la perdre en bougeant. */
    private static void viser(Dessin2D d, Cible c, Repere r) {
        if (ModeTaille.enTirant()) return;
        int mieux = -1;
        float loin = d.haut * .035F;
        for (int a = 0; a < 3; a++) {
            double[][] f = ancre(c, a);
            Vec3 bas = r.monde(f[0]), u = r.direction(f[1]);
            float[] p = d.point(bas), q = d.point(bas.add(u.scale(zone(d, bas) * 1.1 + .1)));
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
        int couleur = ModeTaille.refus != null && ModeTaille.refus.axe() == axe ? ROUGE : actif ? clair(COULEURS[axe]) : COULEURS[axe];
        boolean versNous = u.dot(d.oeil.subtract(pied)) > 0;
        for (int i = 0; i < 2; i++) {
            boolean pointe = versNous == (i == 1);
            tronc(d, pied, u, v, w, e, pointe ? .54 : 0, pointe ? .96 : .55, pointe ? .17 : .05, pointe ? 0 : .05, couleur);
        }
        float[] a = d.point(pied), b = d.point(pied.add(u.scale(e)));
        if (a == null || b == null) return;
        float x = b[0] - a[0], y = b[1] - a[1], n = Math.max(1, (float) Math.hypot(x, y));
        String chiffre = Integer.toString(ModeTaille.taille(c.forme())[axe]), texte = actif ? Component.translatable("gui.sc_resizer." + NOMS[axe]).getString() + " " + chiffre : chiffre;
        float demi = Minecraft.getInstance().font.width(texte) * petit() / 2;
        textes.add(new Etiquette(texte, b[0] + x / n * (demi + 5), b[1] + y / n * 8, couleur, true));
    }

    private static void tronc(Dessin2D d, Vec3 pied, Vec3 u, Vec3 v, Vec3 w, double e, double y0, double y1, double r0, double r1, int couleur) {
        double b = .02;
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

    private static int clair(int c) {
        return c & 0xFF000000 | ((c >> 16 & 255) + 255) / 2 << 16 | ((c >> 8 & 255) + 255) / 2 << 8 | ((c & 255) + 255) / 2;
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
            textes.add(new Etiquette(Integer.toString(i), p[0], p[1], i == possibles.getLast() ? ROUGE : vif ? clair(COULEURS[axe]) : COULEURS[axe] & 0xB0FFFFFF, false));
        }
    }

    /** Un cran de moins que l'interface dès l'échelle 3 : petit, mais toujours sur des pixels entiers donc net. */
    private static float petit() {
        int e = (int) Minecraft.getInstance().getWindow().getGuiScale();
        return e >= 3 ? (e - 1F) / e : 1;
    }

    /** Texte en petit, coin haut gauche en (x, y), posé sur un pixel entier de l'écran. */
    private static void petit(Font f, GuiGraphicsExtractor g, String texte, float x, float y, int couleur, boolean cerne) {
        float e = petit(), pixel = (int) Minecraft.getInstance().getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().translate(Math.round(x * pixel) / pixel, Math.round(y * pixel) / pixel);
        g.pose().scale(e, e);
        if (cerne) for (int[] o : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) g.text(f, texte, o[0], o[1], couleur & 0xFF000000 | 0x0C1016, false);
        g.text(f, texte, 0, 0, couleur, false);
        g.pose().popMatrix();
    }

    /** Un texte posé dans le monde, sans fond : un cerne fin le garde lisible sur ciel clair comme sur sol sombre. */
    private record Etiquette(String texte, float x, float y, int couleur, boolean garde) {
        void ecrire(Font f, GuiGraphicsExtractor g, Dessin2D d) {
            float n = f.width(texte) * petit(), cx = garde ? Math.clamp(x, n / 2 + 4, Math.max(n / 2 + 4, d.large - n / 2 - 4)) : x, cy = garde ? Math.clamp(y, 8, d.haut - 48) : y;
            petit(f, g, texte, cx - n / 2, cy - 4 * petit(), couleur, true);
        }
    }

    // --- Bandeau, juste au-dessus de la barre d'objets ---

    private record Mot(String texte, int couleur) {}

    private static float basVu = Float.NaN;
    private static long vuLe;

    /** Hors réglage : une seule ligne, seulement avec une forme réglable en main. */
    private static void invite(Minecraft mc, GuiGraphicsExtractor g) {
        var b = mc.gui.screen() == null ? Cible.choisi(mc.player) : null;
        if (b == null) return;
        int[] t = ModeTaille.taille(fr.scaddons.resizer.Piece.forme(b));
        List<Mot> l = new ArrayList<>();
        for (int a = 0; a < 3; a++) {
            if (a > 0) l.add(new Mot(" × ", GRIS));
            l.add(new Mot(Integer.toString(t[a]), COULEURS[a]));
        }
        l.add(new Mot("   " + Component.translatable("gui.sc_resizer.hint.open", ModeTaille.TOUCHE.getTranslatedKeyMessage()).getString(), GRIS));
        bandeau(mc, g, List.of(l), false);
    }

    private static void panneau(Minecraft mc, GuiGraphicsExtractor g, Cible c) {
        int[] t = ModeTaille.taille(c.forme());
        ModeTaille.Bilan b = ModeTaille.bilan(c);
        ModeTaille.Refus non = ModeTaille.refus;
        int n = Forme.marches(t[1]), axe = ModeTaille.axe();
        List<Mot> tailles = new ArrayList<>();
        for (int a = 0; a < 3; a++) {
            boolean rouge = non != null && non.axe() == a;
            tailles.add(new Mot((a > 0 ? "   " : "") + Component.translatable("gui.sc_resizer." + NOMS[a]).getString() + " ", a == axe ? 0xFFFFFFFF : GRIS));
            tailles.add(new Mot(Integer.toString(t[a]), rouge ? ROUGE : a == axe ? clair(COULEURS[a]) : COULEURS[a]));
        }
        if (non != null) {
            bandeau(mc, g, List.of(tailles, List.of(new Mot(non.texte().getString(), 0xFFFFFFFF))), true);
            return;
        }
        String forme = c.forme() == Forme.ESCALIER ? Component.translatable("gui.sc_resizer.steps", n, Math.round(t[1] * 100F / n)).getString()
            : Component.translatable("gui.sc_resizer.angle", Math.round(Math.toDegrees(Math.atan2(t[1], t[0])))).getString();
        String acier = Component.translatable("gui.sc_resizer.steel", b.acier()).getString();
        String masse = Component.translatable("gui.sc_resizer.mass", NumberFormat.getIntegerInstance(Locale.FRANCE).format(Math.round(b.masse() / 10) * 10).replace('\u202f', ' ')).getString();
        String touches = (ModeTaille.enTirant() ? Component.translatable("gui.sc_resizer.hint.pull")
            : axe >= 0 ? Component.translatable("gui.sc_resizer.hint.drag." + axe) : Component.translatable("gui.sc_resizer.hint.aim", ModeTaille.TOUCHE.getTranslatedKeyMessage())).getString();
        bandeau(mc, g, List.of(tailles, List.of(new Mot(forme + " · " + acier + " · " + masse, CLAIR), new Mot("   " + touches, GRIS))), false);
    }

    private static void bandeau(Minecraft mc, GuiGraphicsExtractor g, List<List<Mot>> lignes, boolean refus) {
        Font f = mc.font;
        float e = petit(), pas = 9 * e + 1, haut = lignes.size() * pas + 2, large = 0;
        for (List<Mot> l : lignes) large = Math.max(large, largeur(f, l) * e + 10);
        float bas = Place.bas(mc, g, haut), x = Place.gauche(mc, g, large, bas - haut, bas);
        // Il glisse quand la place change (nom de l'objet, message), et se pose d'un coup quand il apparaît.
        long t = net.minecraft.util.Util.getMillis();
        basVu = Float.isNaN(basVu) || t - vuLe > 250 ? bas : bas + (basVu - bas) * (float) Math.exp((vuLe - t) / 60.0);
        vuLe = t;
        float y = basVu - haut;
        g.fill(Math.round(x), Math.round(y), Math.round(x + large), Math.round(basVu), refus ? FOND_REFUS : FOND);
        for (int i = 0; i < lignes.size(); i++) {
            float cx = x + (large - largeur(f, lignes.get(i)) * e) / 2;
            for (Mot m : lignes.get(i)) {
                petit(f, g, m.texte(), cx, y + 2 + i * pas, m.couleur(), false);
                cx += f.width(m.texte()) * e;
            }
        }
    }

    private static int largeur(Font f, List<Mot> l) {
        int n = 0;
        for (Mot m : l) n += f.width(m.texte());
        return n;
    }
}
