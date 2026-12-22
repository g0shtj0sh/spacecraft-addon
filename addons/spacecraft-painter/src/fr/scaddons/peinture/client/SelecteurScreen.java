package fr.scaddons.peinture.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.spacecraft.ship.ShipRaycast;
import fr.scaddons.peinture.Materiau;
import fr.scaddons.peinture.PaintOps;
import fr.scaddons.peinture.Peinture;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Sélecteur complet : carré saturation / luminosité, teinte, champs HEX RVB TSL, couleurs principale et secondaire,
 * pipette, couleurs enregistrées (clic = prendre, double-clic = prendre et fermer, Maj + clic = remplacer, clic droit =
 * supprimer, glisser = ranger), matériaux (clic ou molette) et aperçu. S'ouvre avec CTRL, pistolet en main. Le réglage part au serveur à la fermeture (Échap, CTRL ou la croix).
 * Panneau fixe de 312x230 : tient dans l'écran minimal de Minecraft (320x240) à toutes les échelles.
 * Mise en page : maquette/interface.html.
 */
public final class SelecteurScreen extends Screen {
    private static final int W = 312, H = 230, SV = 96, CASE = 12, COLONNES = 11, MAT = 20;
    private static final String[] CHAMPS = {"hex", "r", "v", "b", "t", "s", "l"};

    private final InputConstants.Key key;
    private final Peinture avant;
    private final int secondaireAvant;
    /** Couleur en cours : TSL gardé à part, sinon la teinte se perdrait dans les gris et les noirs. */
    private float t, s, l;
    private int rvb, secondaire;
    private boolean peinte;
    private Materiau materiau;

    private final EditBox[] champs = new EditBox[CHAMPS.length];
    private boolean majChamps;
    private int x0, y0;
    /** Glisser en cours : 0 rien, 1 carré, 2 teinte, 3 couleur enregistrée. */
    private int glisse;
    private int casePrise = -1;
    private boolean toucheSeule;
    /** Faux tant que l'appui qui a ouvert l'écran n'est pas relâché : tenir la touche ne doit pas refermer aussitôt. */
    private boolean relachee;
    private Component message;
    private int messageFin;

    public SelecteurScreen(InputConstants.Key key, Peinture avant, int secondaire) {
        super(Component.translatable("screen.sc_painter.titre"));
        this.key = key;
        this.relachee = !ToucheInterface.isHeld(key);
        this.avant = avant;
        this.secondaire = this.secondaireAvant = secondaire;
        this.materiau = avant.materiau();
        this.peinte = avant.peinte();
        this.rvb = avant.rvb();
        versTsl();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        for (int i = 0; i < champs.length; i++) {
            int n = i;
            EditBox e = new EditBox(font, x0 + 139, y0 + 19 + i * 14, 42, 9, label(CHAMPS[i]));
            e.setBordered(false);
            e.setTextShadow(false);
            e.setTextColor(Dessin.TEXT);
            e.setMaxLength(i == 0 ? 7 : 3);
            champs[i] = addRenderableWidget(e);
            e.setResponder(v -> saisie(n, v));
        }
        ecrireChamps(-1);
    }

    private static Component label(String cle) {
        return Component.translatable("screen.sc_painter." + cle);
    }

    private Peinture peinture() {
        return peinte ? Peinture.de(rvb, materiau) : Peinture.AUCUNE;
    }

    @Override
    public void onClose() {
        if (!peinture().equals(avant) || secondaire != secondaireAvant) Reglage.envoyer(peinture(), secondaire);
        super.onClose();
    }

    // ---------- couleur ----------

    private void versTsl() {
        float r = (rvb >> 16 & 255) / 255f, v = (rvb >> 8 & 255) / 255f, b = (rvb & 255) / 255f;
        float max = Math.max(r, Math.max(v, b)), d = max - Math.min(r, Math.min(v, b));
        if (d > 0) t = (max == r ? (v - b) / d + 6 : max == v ? (b - r) / d + 2 : (r - v) / d + 4) / 6 % 1;
        if (max > 0) s = d / max;
        l = max;
    }

    static int deTsl(float t, float s, float l) {
        return canal(5, t, s, l) << 16 | canal(3, t, s, l) << 8 | canal(1, t, s, l);
    }

    private static int canal(int n, float t, float s, float l) {
        float k = (n + t * 6) % 6;
        return Math.round(255 * (l - l * s * Math.max(0, Math.min(1, Math.min(k, 4 - k)))));
    }

    private void prendre(int c) {
        rvb = c & 0xFFFFFF;
        peinte = true;
        versTsl();
        ecrireChamps(-1);
    }

    private void prendreTsl(int saufChamp) {
        rvb = deTsl(t, s, l);
        peinte = true;
        ecrireChamps(saufChamp);
    }

    /** Met les champs à jour, sauf celui que le joueur est en train d'écrire. */
    private void ecrireChamps(int sauf) {
        if (champs[0] == null) return;
        String[] v = {Peinture.hex(rvb).substring(1), "" + (rvb >> 16 & 255), "" + (rvb >> 8 & 255), "" + (rvb & 255),
            "" + Math.round(t * 360) % 360, "" + Math.round(s * 100), "" + Math.round(l * 100)};
        majChamps = true;
        for (int i = 0; i < v.length; i++) {
            if (i == sauf || champs[i].getValue().equals(v[i])) continue;
            champs[i].setValue(v[i]);
            champs[i].moveCursorToStart(false);
        }
        majChamps = false;
    }

    private void saisie(int i, String v) {
        if (majChamps) return;
        if (i == 0) {
            Peinture p = Peinture.couleur(v.trim());
            if (p == null || !p.peinte()) return;
            rvb = p.rvb();
        } else {
            if (!v.matches("[0-9]{1,3}")) return;
            int n = Integer.parseInt(v);
            if (i >= 4) {
                if (i == 4) t = n % 360 / 360f;
                else if (i == 5) s = Math.min(n, 100) / 100f;
                else l = Math.min(n, 100) / 100f;
                prendreTsl(i);
                return;
            }
            int decalage = (3 - i) * 8;
            rvb = rvb & ~(255 << decalage) | Math.min(n, 255) << decalage;
        }
        peinte = true;
        versTsl();
        ecrireChamps(i);
    }

    /** On ne fait que lire une couleur : bien plus loin que la portée de la main. */
    private static final double PORTEE_PIPETTE = 64;

    /** Couleur et matériau du bloc que le joueur vise (sol ou vaisseau). */
    private void pipette() {
        Peinture p = null;
        Optional<ShipRaycast.Hit> v = PaintOps.shipHit(minecraft.player, PORTEE_PIPETTE);
        HitResult sol = minecraft.player.pick(PORTEE_PIPETTE, 1f, false);
        // le plus proche des deux : un bloc au sol peut cacher un vaisseau
        if (v.isPresent() && (sol.getType() != HitResult.Type.BLOCK
                || PaintOps.shipHit(minecraft.player, sol.getLocation().distanceTo(minecraft.player.getEyePosition())).isPresent())) {
            BlockState st = v.get().ship().getBlockState(v.get().localPos());
            if (PaintOps.paintable(st)) p = PaintOps.colorShip(v.get().ship(), v.get().localPos(), st);
        } else if (sol instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK) {
            BlockState st = minecraft.level.getBlockState(h.getBlockPos());
            if (PaintOps.paintable(st)) p = PaintOps.colorWorld(minecraft.level, h.getBlockPos(), st);
        }
        if (p == null) {
            dire(Component.translatable("screen.sc_painter.pipette_rien"));
        } else if (p.peinte()) {
            materiau = p.materiau();
            prendre(p.rvb());
        } else {
            peinte = false;
        }
    }

    private void dire(Component c) {
        message = c;
        messageFin = 60;
    }

    @Override
    public void tick() {
        if (!ToucheInterface.isHeld(key)) relachee = true;
        if (messageFin > 0 && --messageFin == 0) message = null;
    }

    // ---------- souris ----------

    private static boolean dans(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private int bas() {
        return y0 + 144;
    }

    /** Case de couleur enregistrée sous la souris (0..32), ou -1. */
    private int caseSous(double mx, double my) {
        int x = x0 + 7, y = bas() + 11;
        return dans(mx, my, x, y, COLONNES * CASE, 3 * CASE) ? (int) (mx - x) / CASE + (int) (my - y) / CASE * COLONNES : -1;
    }

    private int recenteSous(double mx, double my) {
        int i = dans(mx, my, x0 + 7, bas() + 61, Palette.MAX_RECENTES * CASE, CASE) ? (int) (mx - x0 - 7) / CASE : -1;
        return i < Palette.RECENTES.size() ? i : -1;
    }

    private int materiauSous(double mx, double my) {
        int x = x0 + 148, y = bas() + 11;
        int i = dans(mx, my, x, y, 8 * MAT, 2 * MAT) ? (int) (mx - x) / MAT + (int) (my - y) / MAT * 8 : -1;
        return i < Materiau.values().length ? i : -1;
    }

    /** Bouton sous la souris : 1 inverser, 2 pipette, 3 gomme, 4 copier, 5 coller, 6 fermer, 7 « avant », 8 secondaire, 9 textures connectées ; 0 rien. */
    private int boutonSous(double mx, double my) {
        int y = y0 + 123;
        if (dans(mx, my, x0 + 39, y, 52, 14)) return 1;
        if (dans(mx, my, x0 + 94, y, 48, 14)) return 2;
        if (dans(mx, my, x0 + 145, y, 42, 14)) return 3;
        if (dans(mx, my, xCopier(), bas() + 49, font.width(label("copier")), 11)) return 4;
        if (dans(mx, my, xColler(), bas() + 49, font.width(label("coller")), 11)) return 5;
        if (dans(mx, my, x0 + W - 13, y0 + 1, 12, 11)) return 6;
        if (dans(mx, my, x0 + 194, y0 + 128, 56, 10)) return 7;
        if (dans(mx, my, x0 + 25, y0 + 126, 10, 15) || dans(mx, my, x0 + 18, y0 + 135, 17, 6)) return 8;
        if (dans(mx, my, x0 + 7, bas() + 74, 12 + font.width(label("connectees")), 11)) return 9;
        return 0;
    }

    private int xColler() {
        return x0 + 138 - font.width(label("coller"));
    }

    private int xCopier() {
        return xColler() - 7 - font.width(label("copier"));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        toucheSeule = false;
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, doubleClick)) return true;
        setFocused(null);
        int c = caseSous(mx, my);
        List<Integer> pal = Palette.ENREGISTREES;
        if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            if (c >= 0 && c < pal.size()) {
                pal.remove(c);
                Palette.sauver();
            }
            return true;
        }
        if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (dans(mx, my, x0 + 6, y0 + 17, SV + 2, SV + 2)) glisse = 1;
        else if (dans(mx, my, x0 + 106, y0 + 17, 14, SV + 2)) glisse = 2;
        if (glisse != 0) {
            glisser(mx, my);
            return true;
        }
        if (c >= 0) {
            boolean maj = (e.modifiers() & 1) != 0; // GLFW_MOD_SHIFT
            if (c < pal.size() && maj) {
                pal.set(c, rvb);
                Palette.sauver();
            } else if (c < pal.size()) {
                prendre(pal.get(c));
                if (doubleClick) {
                    onClose();
                    return true;
                }
                glisse = 3;
                casePrise = c;
            } else if (c == pal.size()) {
                Palette.ajouter(rvb);
            }
            return true;
        }
        int r = recenteSous(mx, my), m = materiauSous(mx, my);
        if (r >= 0) {
            prendre(Palette.RECENTES.get(r));
            if (doubleClick) {
                onClose();
                return true;
            }
        }
        if (m >= 0) {
            materiau = Materiau.values()[m];
            peinte = true;
        }
        switch (boutonSous(mx, my)) {
            case 1, 8 -> {
                int p = rvb;
                prendre(secondaire);
                secondaire = p;
            }
            case 2 -> pipette();
            case 3 -> {
                peinte = false;
                materiau = Materiau.STANDARD;
            }
            case 4 -> {
                minecraft.keyboardHandler.setClipboard(Palette.texte());
                dire(Component.translatable("screen.sc_painter.copie", pal.size()));
            }
            case 5 -> dire(Component.translatable("screen.sc_painter.colle", Palette.coller(minecraft.keyboardHandler.getClipboard())));
            case 6 -> onClose();
            case 7 -> {
                materiau = avant.materiau();
                prendre(avant.rvb());
                peinte = avant.peinte();
            }
            case 9 -> {
                Palette.connectees = !Palette.connectees;
                Palette.sauver();
                Rafraichir.tout();
            }
            default -> { }
        }
        return true;
    }

    private void glisser(double mx, double my) {
        float fx = Math.clamp((float) (mx - x0 - 7) / (SV - 1), 0f, 1f), fy = Math.clamp((float) (my - y0 - 18) / (SV - 1), 0f, 1f);
        if (glisse == 1) {
            s = fx;
            l = 1 - fy;
        } else {
            t = Math.min(fy, 0.999f);
        }
        prendreTsl(-1);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (glisse == 1 || glisse == 2) {
            glisser(e.x(), e.y());
            return true;
        }
        if (glisse == 3) {
            int c = caseSous(e.x(), e.y());
            if (c >= 0 && c < Palette.ENREGISTREES.size() && c != casePrise) {
                Palette.ENREGISTREES.add(c, Palette.ENREGISTREES.remove(casePrise));
                casePrise = c;
            }
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (glisse == 3) Palette.sauver();
        glisse = 0;
        casePrise = -1;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0) return false;
        Materiau[] m = Materiau.values();
        materiau = m[Math.floorMod(materiau.ordinal() - (int) Math.signum(dy), m.length)];
        peinte = true;
        return true;
    }

    // ---------- clavier : la touche de l'interface, tapée seule, ferme (CTRL + C / V restent utilisables) ----------

    @Override
    public boolean keyPressed(KeyEvent e) {
        toucheSeule = relachee && key.getType() == InputConstants.Type.KEYSYM && e.key() == key.getValue();
        return super.keyPressed(e);
    }

    @Override
    public boolean keyReleased(KeyEvent e) {
        if (e.key() == key.getValue()) relachee = true;
        if (toucheSeule && e.key() == key.getValue()) {
            onClose();
            return true;
        }
        return super.keyReleased(e);
    }

    // ---------- dessin ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x8C000000);
        g.fill(x0, y0, x0 + W, y0 + H, Dessin.PANEL);
        Dessin.cadre(g, x0, y0, W, H, Dessin.EDGE);
        g.fill(x0 + 1, y0 + 1, x0 + W - 1, y0 + 12, Dessin.INSET);
        g.fill(x0 + 1, y0 + 1, x0 + 3, y0 + 12, Dessin.AMBER);
        g.fill(x0 + 1, y0 + 12, x0 + W - 1, y0 + 13, Dessin.AMBER_DIM);
        for (int i = 0; i < champs.length; i++) {
            int y = y0 + 17 + i * 14;
            g.fill(x0 + 135, y, x0 + 183, y + 12, Dessin.SLOT);
            Dessin.cadre(g, x0 + 135, y, 48, 12, champs[i].isFocused() ? Dessin.AMBER : Dessin.SLOT_EDGE);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        super.extractRenderState(g, mx, my, partialTick);
        int bouton = boutonSous(mx, my), couleur = 0xFF000000 | rvb, apercu = peinte ? couleur : 0xFFFFFFFF;
        g.text(font, title, x0 + 6, y0 + 3, Dessin.AMBER, false);
        g.text(font, "x", x0 + W - 10, y0 + 2, bouton == 6 ? Dessin.AMBER : Dessin.TEXT_DIM, false);

        // carré saturation / luminosité : une bande dégradée par colonne
        int sx = x0 + 7, sy = y0 + 18;
        Dessin.cadre(g, sx - 1, sy - 1, SV + 2, SV + 2, Dessin.DARK);
        for (int i = 0; i < SV; i++) g.fillGradient(sx + i, sy, sx + i + 1, sy + SV, 0xFF000000 | deTsl(t, i / (SV - 1f), 1), 0xFF000000);
        int px = sx + Math.round(s * (SV - 1)), py = sy + Math.round((1 - l) * (SV - 1));
        Dessin.cadre(g, px - 3, py - 3, 7, 7, 0xFFFFFFFF);
        Dessin.cadre(g, px - 2, py - 2, 5, 5, 0xFF000000);
        // teinte
        int hx = x0 + 108;
        Dessin.cadre(g, hx - 1, sy - 1, 12, SV + 2, Dessin.DARK);
        for (int i = 0; i < 6; i++) g.fillGradient(hx, sy + i * 16, hx + 10, sy + i * 16 + 16, 0xFF000000 | deTsl(i / 6f, 1, 1), 0xFF000000 | deTsl((i + 1) % 6 / 6f, 1, 1));
        int ty = sy + Math.round(t * (SV - 1));
        g.fill(hx - 2, ty - 1, hx + 12, ty, 0xFFFFFFFF);
        g.fill(hx - 2, ty, hx + 12, ty + 1, 0xFF000000);
        for (int i = 0; i < champs.length; i++) g.text(font, i == 0 ? Component.literal("#") : label(CHAMPS[i]), x0 + 125, y0 + 19 + i * 14, Dessin.TEXT_DIM, false);

        // aperçu en 3D
        g.fill(x0 + 194, y0 + 17, x0 + 305, y0 + 115, Dessin.SLOT);
        Dessin.cadre(g, x0 + 194, y0 + 17, 111, SV + 2, Dessin.SLOT_EDGE);
        Dessin.cube(g, materiau, apercu, x0 + 249.5f, y0 + 62, 33);
        Dessin.centre(g, font, peinte ? materiau.nom() : Component.translatable("color.sc_painter.none"), x0 + 249, y0 + 103, Dessin.TEXT);

        // principale / secondaire, boutons, avant / après
        int oy = y0 + 119;
        g.fill(x0 + 18, oy + 7, x0 + 35, oy + 22, Dessin.DARK);
        g.fill(x0 + 19, oy + 8, x0 + 34, oy + 21, 0xFF000000 | secondaire);
        g.fill(x0 + 6, oy, x0 + 25, oy + 16, 0xFFFFFFFF);
        g.fill(x0 + 7, oy + 1, x0 + 24, oy + 15, Dessin.DARK);
        g.fill(x0 + 8, oy + 2, x0 + 23, oy + 14, couleur);
        bouton(g, x0 + 39, 52, "inverser", bouton == 1, false);
        bouton(g, x0 + 94, 48, "pipette", bouton == 2, false);
        bouton(g, x0 + 145, 42, "gomme", bouton == 3, !peinte);
        g.text(font, label("avant"), x0 + 195, oy, Dessin.TEXT_DIM, false);
        g.text(font, label("apres"), x0 + 305 - font.width(label("apres")), oy, Dessin.TEXT_DIM, false);
        g.fill(x0 + 194, oy + 9, x0 + 250, oy + 19, avant.argb());
        g.fill(x0 + 250, oy + 9, x0 + 305, oy + 19, apercu);
        Dessin.cadre(g, x0 + 194, oy + 9, 111, 10, bouton == 7 ? Dessin.AMBER : Dessin.DARK);

        // couleurs enregistrées et récentes
        int by = bas(), sous = caseSous(mx, my), n = Palette.ENREGISTREES.size();
        g.text(font, label("enregistrees"), x0 + 7, by, Dessin.AMBER, false);
        for (int i = 0; i < Palette.MAX; i++) {
            int x = x0 + 7 + i % COLONNES * CASE, y = by + 11 + i / COLONNES * CASE;
            int c = i < n ? Palette.ENREGISTREES.get(i) : -1;
            pastille(g, x, y, c < 0 ? Dessin.SLOT : 0xFF000000 | c, i == casePrise || i == sous && i <= n || peinte && c == rvb);
            if (i == n) g.text(font, "+", x + 3, y + 2, i == sous ? Dessin.AMBER : Dessin.TEXT_DIM, false);
        }
        g.text(font, label("recentes"), x0 + 7, by + 51, Dessin.TEXT_DIM, false);
        g.text(font, label("copier"), xCopier(), by + 51, bouton == 4 ? Dessin.AMBER : Dessin.TEXT, false);
        g.text(font, label("coller"), xColler(), by + 51, bouton == 5 ? Dessin.AMBER : Dessin.TEXT, false);
        int rec = recenteSous(mx, my);
        for (int i = 0; i < Palette.RECENTES.size(); i++) pastille(g, x0 + 7 + i * CASE, by + 61, 0xFF000000 | Palette.RECENTES.get(i), i == rec);

        // réglage d'affichage : case à cocher
        g.fill(x0 + 7, by + 75, x0 + 16, by + 84, Dessin.SLOT);
        Dessin.cadre(g, x0 + 7, by + 75, 9, 9, bouton == 9 ? Dessin.AMBER : Dessin.SLOT_EDGE);
        if (Palette.connectees) g.fill(x0 + 9, by + 77, x0 + 14, by + 82, Dessin.AMBER);
        g.text(font, label("connectees"), x0 + 19, by + 76, bouton == 9 ? Dessin.AMBER : Dessin.TEXT, false);

        // matériaux, dans la couleur choisie
        int mm = materiauSous(mx, my);
        Materiau montre = mm >= 0 ? Materiau.values()[mm] : materiau;
        g.text(font, label("materiau"), x0 + 148, by, Dessin.AMBER, false);
        g.text(font, montre.nom(), x0 + 305 - font.width(montre.nom()), by, Dessin.TEXT, false);
        for (Materiau m : Materiau.values()) {
            int x = x0 + 148 + m.ordinal() % 8 * MAT, y = by + 11 + m.ordinal() / 8 * MAT;
            g.fill(x, y, x + 18, y + 18, m == materiau || m == montre && mm >= 0 ? Dessin.AMBER : Dessin.DARK);
            Dessin.bloc(g, m, apercu, x + 1, y + 1, 16, 1f);
        }
        Component note = message != null ? message : sous >= 0 && sous < n ? label("aide_case") : sous == n ? label("aide_ajout")
            : montre == Materiau.NEON ? label("note_neon") : montre.reflet ? label("note_reflet") : null;
        if (note != null) g.textWithWordWrap(font, note, x0 + 148, by + 53, 157, message != null ? Dessin.TEXT : Dessin.TEXT_DIM, false);
    }

    private void pastille(GuiGraphicsExtractor g, int x, int y, int c, boolean choisie) {
        g.fill(x, y, x + 11, y + 11, choisie ? Dessin.AMBER : Dessin.DARK);
        g.fill(x + 1, y + 1, x + 10, y + 10, c);
    }

    private void bouton(GuiGraphicsExtractor g, int x, int w, String cle, boolean survol, boolean actif) {
        int y = y0 + 123;
        g.fill(x, y, x + w, y + 14, survol || actif ? Dessin.INSET : Dessin.PANEL);
        Dessin.cadre(g, x, y, w, 14, survol || actif ? Dessin.AMBER : Dessin.EDGE);
        Dessin.centre(g, font, label(cle), x + w / 2, y + 3, survol || actif ? Dessin.AMBER : Dessin.TEXT);
    }
}
