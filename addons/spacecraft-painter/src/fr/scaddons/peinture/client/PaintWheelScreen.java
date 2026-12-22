package fr.scaddons.peinture.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.scaddons.peinture.Materiau;
import fr.scaddons.peinture.Peinture;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Roue du pistolet, tant que la touche (CTRL) est tenue : gomme en haut puis les 16 premières couleurs enregistrées ;
 * arc extérieur = couleurs récentes ; molette = matériau. Relâcher sur une couleur = la prendre, au centre = garder la
 * couleur (avec le matériau choisi). Clic au centre = sélecteur complet. Échap = annuler. Le jeu continue derrière.
 *
 * Principe repris du menu « roue » d'Orbital Laser (Stink-O, licence MIT), code réécrit pour cet addon.
 */
public final class PaintWheelScreen extends Screen {
    private static final float R_IN = 30f, R_OUT = 72f, R_HOVER = 80f, CENTRE = 26f, REC_IN = 86f, REC_OUT = 97f;
    private static final double REC_PAS = 0.2;
    /** Zones visées : -1 rien, 0 gomme, 1..n couleurs, CENTRE_ID, RECENTE + i. */
    private static final int CENTRE_ID = 100, RECENTE = 200;

    private final InputConstants.Key key;
    private final Peinture depart;
    private final int secondaire;
    private final List<Integer> couleurs = List.copyOf(Palette.ENREGISTREES.subList(0, Math.min(16, Palette.ENREGISTREES.size())));
    private final List<Integer> recentes = List.copyOf(Palette.RECENTES);
    private Materiau materiau;
    private boolean fini;

    public PaintWheelScreen(InputConstants.Key key, Peinture depart, int secondaire) {
        super(Component.translatable("screen.sc_painter.titre"));
        this.key = key;
        this.depart = depart;
        this.secondaire = secondaire;
        this.materiau = depart.materiau();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private float cy() {
        return height / 2f + 2;
    }

    // ---------- choix ----------

    private int zone(double mx, double my) {
        double dx = mx - width / 2f, dy = my - cy(), r = Math.sqrt(dx * dx + dy * dy), a = Math.atan2(dx, -dy); // 0 = haut, sens horaire
        if (r < CENTRE) return CENTRE_ID;
        if (r >= REC_IN - 2 && Math.abs(a) < REC_PAS * Palette.MAX_RECENTES / 2) {
            int i = (int) Math.floor(a / REC_PAS + Palette.MAX_RECENTES / 2.0);
            if (i >= 0 && i < recentes.size()) return RECENTE + i;
        }
        int n = couleurs.size() + 1;
        double pas = 2 * Math.PI / n;
        return (int) Math.floor((a + 2 * Math.PI + pas / 2) / pas) % n;
    }

    private Peinture peinture(int zone) {
        if (zone == 0) return Peinture.AUCUNE;
        if (zone == CENTRE_ID) return depart.peinte() || materiau == depart.materiau() ? new Peinture(depart.peinte(), depart.rvb(), materiau) : Peinture.de(0xFFFFFF, materiau);
        return Peinture.de(zone >= RECENTE ? recentes.get(zone - RECENTE) : couleurs.get(zone - 1), materiau);
    }

    private void choisir(double mx, double my) {
        if (fini) return;
        fini = true;
        Peinture p = peinture(zone(mx, my));
        if (!p.equals(depart)) {
            Reglage.envoyer(p, secondaire);
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.5F));
        }
        onClose();
    }

    private void choisirSousSouris() {
        Minecraft mc = Minecraft.getInstance();
        choisir(mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow()));
    }

    @Override
    public void tick() {
        if (!PaintWheelKey.isHeld(key)) choisirSousSouris();
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (key.getType() == InputConstants.Type.KEYSYM && event.key() == key.getValue()) {
            choisirSousSouris();
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (zone(event.x(), event.y()) == CENTRE_ID) {
                fini = true;
                minecraft.gui.setScreen(new SelecteurScreen(key, depart, peinture(CENTRE_ID), secondaire));
            } else {
                choisir(event.x(), event.y());
            }
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            fini = true;
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0) return false;
        Materiau[] m = Materiau.values();
        materiau = m[Math.floorMod(materiau.ordinal() - (int) Math.signum(dy), m.length)];
        return true;
    }

    // ---------- dessin ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x8C000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        int vise = zone(mx, my), n = couleurs.size() + 1;
        float cx = width / 2f, cy = cy();
        double pas = 2 * Math.PI / n, vide = 0.035;
        Peinture montre = vise == 0 ? depart : peinture(vise);
        int ix = Math.round(cx), iy = Math.round(cy);
        // centre : couleur visée + matériau ; le disque est découpé par l'anneau dessiné par-dessus
        Dessin.bloc(g, materiau, montre.argb(), ix - 22, iy - 22, 44, 1f);
        Dessin.Mesh m = new Dessin.Mesh();
        m.ring(cx, cy, 21, 33, 0, 2 * Math.PI, Dessin.PANEL);
        m.ring(cx, cy, 21, 23, 0, 2 * Math.PI, vise == CENTRE_ID ? Dessin.AMBER : Dessin.EDGE);
        m.ring(cx, cy, 27, R_OUT + 3, 0, 2 * Math.PI, Dessin.DARK);
        m.ring(cx, cy, 26, 27, 0, 2 * Math.PI, Dessin.EDGE);
        m.ring(cx, cy, R_OUT + 3, R_OUT + 4, 0, 2 * Math.PI, Dessin.EDGE);
        for (int i = 0; i < n; i++) {
            double a = i * pas - pas / 2 + vide, b = i * pas + pas / 2 - vide;
            boolean h = i == vise;
            float r = h ? R_HOVER : R_OUT;
            if (i == 0) { // gomme
                m.ring(cx, cy, R_IN, r, a, b, 0xFF4E5662);
                m.ring(cx, cy, R_IN + 6, r - 6, a + 0.04, b - 0.04, 0xFF8C959F);
                m.ring(cx, cy, R_IN + 14, r - 14, a + 0.08, b - 0.08, 0xFF4E5662);
            } else {
                int c = 0xFF000000 | couleurs.get(i - 1);
                m.ring(cx, cy, R_IN, r, a, b, Dessin.shade(c, 0.62f));
                m.ring(cx, cy, R_IN + 2, r - 2, a + 0.02, b - 0.02, c);
                m.ring(cx, cy, r - 5, r - 2, a + 0.02, b - 0.02, Dessin.lighten(c, 0.35f));
            }
            if (h) m.ring(cx, cy, r, r + 2, a, b, Dessin.AMBER);
        }
        for (int i = 0; i < recentes.size(); i++) {
            double a = (i - Palette.MAX_RECENTES / 2.0) * REC_PAS + 0.02, b = a + REC_PAS - 0.04;
            m.ring(cx, cy, REC_IN, REC_OUT, a, b, vise == RECENTE + i ? Dessin.AMBER : Dessin.DARK);
            m.ring(cx, cy, REC_IN + 1, REC_OUT - 1, a + 0.012, b - 0.012, 0xFF000000 | recentes.get(i));
        }
        m.submit(g, width, height);

        Component haut = vise == 0 ? Component.translatable("screen.sc_painter.gomme") : new Peinture(montre.peinte(), montre.rvb(), Materiau.STANDARD).nom();
        int tw = font.width(haut), ty = Math.max(2, iy - 118);
        g.fill(ix - tw / 2 - 6, ty - 2, ix + tw / 2 + 5, ty + 10, Dessin.INSET);
        g.fill(ix - tw / 2 - 6, ty - 2, ix - tw / 2 - 4, ty + 10, Dessin.AMBER);
        Dessin.centre(g, font, haut, ix, ty, Dessin.TEXT);
        // matériau en cours, sous la roue
        int by = iy + 83;
        g.fill(ix - 60, by, ix + 60, by + 13, Dessin.INSET);
        Dessin.cadre(g, ix - 60, by, 120, 13, Dessin.EDGE);
        Dessin.bloc(g, materiau, montre.argb(), ix - 58, by + 2, 9, 1f);
        Dessin.centre(g, font, Component.literal("< ").append(materiau.nom()).append(" >"), ix + 4, by + 3, Dessin.TEXT);
        // aide sur fond plein : elle passe devant la barre d'objets
        Component aide = Component.translatable("screen.sc_painter.aide_roue");
        int aw = font.width(aide), ay = Math.min(height - 11, by + 18);
        g.fill(ix - aw / 2 - 5, ay - 3, ix + aw / 2 + 5, ay + 11, Dessin.INSET);
        Dessin.centre(g, font, aide, ix, ay, Dessin.TEXT_DIM);
    }
}
