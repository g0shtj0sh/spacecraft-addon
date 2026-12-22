package fr.scaddons.peinture.client;

import fr.scaddons.peinture.Materiau;
import fr.scaddons.peinture.Painter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/** Dessin commun aux écrans de Painter : palette des écrans de SpaceCraft (HudPalette, SEScreen), cadres, aperçus de matériau. */
final class Dessin {
    static final int PANEL = 0xFF2B3036, INSET = 0xFF22262B, EDGE = 0xFF59616B, DARK = 0xFF121417;
    static final int SLOT = 0xFF181B1F, SLOT_EDGE = 0xFF434A53, AMBER = 0xFFFFB000, AMBER_DIM = 0xFF7A5A12;
    static final int TEXT = 0xFFDCE1E6, TEXT_DIM = 0xFF8D97A1;

    private Dessin() {}

    static void cadre(GuiGraphicsExtractor g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    static void centre(GuiGraphicsExtractor g, Font f, Component t, int cx, int y, int c) {
        g.text(f, t, cx - f.width(t) / 2, y, c, false);
    }

    /** Un bloc peint vu de face, dans un carré de t pixels (lum = ombre de la face). */
    static void bloc(GuiGraphicsExtractor g, Materiau m, int argb, int x, int y, int t, float lum) {
        if (m == Materiau.STANDARD) { // texture d'origine, lue dans le jar de SpaceCraft du joueur
            image(g, Identifier.fromNamespaceAndPath("spacecraft", "textures/block/light_armor_block.png"), x, y, t, 16, 16, shade(argb, lum));
            return;
        }
        String base = "textures/block/materiau/" + m.id;
        image(g, Identifier.fromNamespaceAndPath(Painter.MOD_ID, base + ".png"), x, y, t, 32, 64, shade(argb, lum));
        if (m.dessus) image(g, Identifier.fromNamespaceAndPath(Painter.MOD_ID, base + "_r.png"), x, y, t, 32, 64, shade(0xFFFFFFFF, lum));
    }

    private static void image(GuiGraphicsExtractor g, Identifier tex, int x, int y, int t, int region, int taille, int teinte) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, t, t, region, region, taille, taille, teinte);
    }

    /** Bloc en 3D (vue isométrique) d'arête s, centré en (cx, cy). */
    static void cube(GuiGraphicsExtractor g, Materiau m, int argb, float cx, float cy, float s) {
        float k = s * 0.87f, h = s * 0.5f;
        face(g, m, argb, 1f, k, h, -k, h, cx, cy - s);
        face(g, m, argb, 0.8f, k, h, 0, s, cx - k, cy - h);
        face(g, m, argb, 0.62f, k, -h, 0, s, cx, cy);
    }

    private static void face(GuiGraphicsExtractor g, Materiau m, int argb, float lum, float a, float b, float c, float d, float e, float f) {
        g.pose().pushMatrix();
        g.pose().mul(new Matrix3x2f(a / 32, b / 32, c / 32, d / 32, e, f));
        bloc(g, m, argb, 0, 0, 32, lum);
        g.pose().popMatrix();
    }

    static int shade(int argb, float k) {
        int r = (int) (((argb >> 16) & 255) * k), gr = (int) (((argb >> 8) & 255) * k), b = (int) ((argb & 255) * k);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }
}
