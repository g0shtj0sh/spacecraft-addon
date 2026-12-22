package fr.scaddons.peinture.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.scaddons.peinture.Materiau;
import fr.scaddons.peinture.Painter;
import java.lang.reflect.Field;
import java.util.Arrays;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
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

    static int lighten(int argb, float k) {
        int r = (argb >> 16) & 255, gr = (argb >> 8) & 255, b = argb & 255;
        r += (int) ((255 - r) * k);
        gr += (int) ((255 - gr) * k);
        b += (int) ((255 - b) * k);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    // ---------- géométrie : secteurs d'anneau en quads (pipeline GUI, sans texture) ----------

    static final class Mesh {
        private float[] xy = new float[2048];
        private int[] col = new int[1024];
        private int n;

        void ring(float cx, float cy, float r0, float r1, double a0, double a1, int c) {
            int steps = Math.max(2, (int) Math.ceil((a1 - a0) / 0.08));
            for (int s = 0; s < steps; s++) {
                double b0 = a0 + (a1 - a0) * s / steps, b1 = a0 + (a1 - a0) * (s + 1) / steps;
                // 0 = haut, sens horaire : x = sin, y = -cos
                float ix0 = cx + r0 * (float) Math.sin(b0), iy0 = cy - r0 * (float) Math.cos(b0);
                float ix1 = cx + r0 * (float) Math.sin(b1), iy1 = cy - r0 * (float) Math.cos(b1);
                float ox0 = cx + r1 * (float) Math.sin(b0), oy0 = cy - r1 * (float) Math.cos(b0);
                float ox1 = cx + r1 * (float) Math.sin(b1), oy1 = cy - r1 * (float) Math.cos(b1);
                // même sens de rotation que GuiGraphicsExtractor.fill (haut-gauche, bas-gauche, bas-droite, haut-droite)
                quad(ox0, oy0, ix0, iy0, ix1, iy1, ox1, oy1, c);
            }
        }

        private void quad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int c) {
            float cross = (x1 - x0) * (y2 - y1) - (y1 - y0) * (x2 - x1);
            if (cross > 0) { // retourner pour garder l'orientation de fill()
                float tx = x1, ty = y1;
                x1 = x3; y1 = y3;
                x3 = tx; y3 = ty;
            }
            ensure(4);
            put(x0, y0, c); put(x1, y1, c); put(x2, y2, c); put(x3, y3, c);
        }

        private void ensure(int more) {
            if (n + more > col.length) {
                col = Arrays.copyOf(col, col.length * 2);
                xy = Arrays.copyOf(xy, xy.length * 2);
            }
        }

        private void put(float x, float y, int c) {
            xy[2 * n] = x;
            xy[2 * n + 1] = y;
            col[n++] = c;
        }

        void submit(GuiGraphicsExtractor g, int w, int h) {
            if (n == 0) return;
            GuiRenderState state = renderState(g);
            if (state == null) return;
            state.addGuiElement(new Quads(Arrays.copyOf(xy, 2 * n), Arrays.copyOf(col, n), n, new ScreenRectangle(0, 0, w, h)));
        }
    }

    private static final Matrix3x2f IDENTITY = new Matrix3x2f();

    private record Quads(float[] xy, int[] col, int n, ScreenRectangle bounds) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer vc) {
            for (int i = 0; i < n; i++) {
                vc.addVertexWith2DPose(IDENTITY, xy[2 * i], xy[2 * i + 1]).setColor(col[i]);
            }
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public ScreenRectangle scissorArea() {
            return null;
        }
    }

    private static Field stateField;

    /** GuiGraphicsExtractor.guiRenderState est privé : lu une fois par réflexion (noms non obfusqués en 26.x). */
    private static GuiRenderState renderState(GuiGraphicsExtractor g) {
        try {
            if (stateField == null) {
                stateField = GuiGraphicsExtractor.class.getDeclaredField("guiRenderState");
                stateField.setAccessible(true);
            }
            return (GuiRenderState) stateField.get(g);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
