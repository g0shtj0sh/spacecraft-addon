package fr.scaddons.peinture.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.scaddons.peinture.PaintColor;
import fr.scaddons.peinture.PaintGunItem;
import fr.scaddons.peinture.SetColorPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.joml.Matrix3x2f;

import java.lang.reflect.Field;
import java.util.Arrays;

/**
 * Menu radial du pistolet de peinture : 17 secteurs (gomme en haut puis les 16 couleurs, sens horaire) autour du curseur.
 * Tant que la touche (CTRL par défaut) est tenue, la souris choisit ; relâcher = choisir, clic gauche = choisir tout de suite,
 * Échap ou relâcher au centre = annuler. Le jeu continue derrière (pas de pause).
 *
 * Principe repris du menu « roue » d'Orbital Laser (Stink-O, code sous licence MIT) : secteurs d'anneau dessinés en quads
 * dans le pipeline GUI, angle de la souris depuis le centre, zone morte au milieu. Code réécrit pour cet addon.
 * Style : celui des écrans et du HUD de SpaceCraft (HudPalette / SEScreen) : panneau ardoise, bord gris, accent ambre.
 */
public final class PaintWheelScreen extends Screen {
    // Palette des écrans SpaceCraft (relevée dans com.spacecraft.client.hud.HudPalette et screen.SEScreen)
    private static final int PANEL = 0xFF2B3036, PANEL_INSET = 0xFF22262B, EDGE = 0xFF59616B, EDGE_DARK = 0xFF121417;
    private static final int AMBER = 0xFFFFB000, AMBER_DIM = 0xFF7A5A12, TEXT = 0xFFDCE1E6, TEXT_DIM = 0xFF8D97A1;
    private static final int DIM_WORLD = 0x8C000000;

    private static final PaintColor[] ORDER = PaintColor.values(); // NONE (gomme) en premier = secteur du haut
    private static final int N = ORDER.length;
    private static final float R_IN = 34f, R_OUT = 78f, R_HOVER_OUT = 86f, DEAD = 22f;

    private final InputConstants.Key key;
    private final PaintColor current;
    private int hovered = -1;
    private boolean done;

    public PaintWheelScreen(InputConstants.Key key, PaintColor current) {
        super(Component.literal("Peinture"));
        this.key = key;
        this.current = current;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------- choix ----------

    private int sectorAt(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (dx * dx + dy * dy < DEAD * DEAD) return -1;
        double a = Math.atan2(dx, -dy); // 0 = haut, sens horaire
        if (a < 0) a += 2 * Math.PI;
        double step = 2 * Math.PI / N;
        return (int) Math.floor((a + step / 2) / step) % N;
    }

    private void pick(int i) {
        if (done) return;
        done = true;
        Minecraft mc = Minecraft.getInstance();
        if (i >= 0 && ClientPlayNetworking.canSend(SetColorPayload.TYPE)) {
            ClientPlayNetworking.send(new SetColorPayload(ORDER[i].ordinal()));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.5F));
        }
        onClose();
    }

    @Override
    public void tick() {
        if (!PaintWheelKey.isHeld(key)) {
            Minecraft mc = Minecraft.getInstance();
            pick(sectorAt(mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow())));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            pick(sectorAt(event.x(), event.y()));
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            pick(-1);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (key.getType() == InputConstants.Type.KEYSYM && event.key() == key.getValue()) {
            Minecraft mc = Minecraft.getInstance();
            pick(sectorAt(mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow())));
            return true;
        }
        return super.keyReleased(event);
    }

    // ---------- dessin ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), DIM_WORLD);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        hovered = sectorAt(mx, my);
        float cx = width / 2f, cy = height / 2f;
        Mesh m = new Mesh();
        double step = 2 * Math.PI / N, gap = 0.035;

        // anneau de fond (cadre sombre puis bord gris), comme les panneaux SpaceCraft
        m.ring(cx, cy, R_IN - 3, R_OUT + 3, 0, 2 * Math.PI, EDGE_DARK);
        m.ring(cx, cy, R_OUT + 3, R_OUT + 4, 0, 2 * Math.PI, EDGE);
        m.ring(cx, cy, R_IN - 4, R_IN - 3, 0, 2 * Math.PI, EDGE);

        for (int i = 0; i < N; i++) {
            double a0 = i * step - step / 2 + gap, a1 = i * step + step / 2 - gap;
            boolean hov = i == hovered;
            float rOut = hov ? R_HOVER_OUT : R_OUT;
            PaintColor c = ORDER[i];
            if (c == PaintColor.NONE) {
                // gomme : damier gris (= « pas de peinture »)
                m.ring(cx, cy, R_IN, rOut, a0, a1, 0xFF4E5662);
                m.ring(cx, cy, R_IN + 6, rOut - 6, a0 + 0.04, a1 - 0.04, 0xFF8C959F);
                m.ring(cx, cy, R_IN + 14, rOut - 14, a0 + 0.08, a1 - 0.08, 0xFF4E5662);
            } else {
                int col = c.argb();
                m.ring(cx, cy, R_IN, rOut, a0, a1, shade(col, 0.62f));       // ombre (bord intérieur)
                m.ring(cx, cy, R_IN + 2, rOut - 2, a0 + 0.02, a1 - 0.02, col); // couleur
                m.ring(cx, cy, rOut - 5, rOut - 2, a0 + 0.02, a1 - 0.02, lighten(col, 0.35f)); // reflet du bord
            }
            if (hov) {
                m.ring(cx, cy, rOut, rOut + 2, a0, a1, AMBER);
                m.ring(cx, cy, R_IN - 2, R_IN, a0, a1, AMBER);
            }
            if (c == current) {
                // repère de la couleur actuelle : petit trait ambre à l'extérieur
                double mid = (a0 + a1) / 2;
                m.ring(cx, cy, rOut + 5, rOut + 8, mid - 0.06, mid + 0.06, AMBER_DIM);
            }
        }
        // centre : disque ardoise
        m.ring(cx, cy, 0, R_IN - 4, 0, 2 * Math.PI, PANEL);
        m.ring(cx, cy, 0, DEAD - 2, 0, 2 * Math.PI, PANEL_INSET);
        m.submit(g, width, height);

        // textes : titre ambre avec trait d'accent et filet (style HudPalette.panel), nom de la couleur visée au centre
        int tw = font.width("PEINTURE");
        int tx = (int) cx - tw / 2, ty = (int) (cy - R_HOVER_OUT - 22);
        g.fill(tx - 6, ty - 3, tx + tw + 4, ty + 10, PANEL_INSET);
        g.fill(tx - 6, ty - 3, tx - 4, ty + 10, AMBER);
        g.fill(tx - 6, ty + 10, tx + tw + 4, ty + 11, AMBER_DIM);
        g.text(font, "PEINTURE", tx, ty, AMBER, false);

        String name = hovered < 0 ? "Annuler" : (ORDER[hovered] == PaintColor.NONE ? "Gomme" : ORDER[hovered].frName());
        int nameCol = hovered < 0 ? TEXT_DIM : TEXT;
        g.text(font, name, (int) cx - font.width(name) / 2, (int) cy - 4, nameCol, false);
        String hint = "Relâcher = choisir   Échap = annuler";
        g.text(font, hint, (int) cx - font.width(hint) / 2, (int) (cy + R_HOVER_OUT + 12), TEXT_DIM, false);
    }

    private static int shade(int argb, float k) {
        int r = (int) (((argb >> 16) & 255) * k), gr = (int) (((argb >> 8) & 255) * k), b = (int) ((argb & 255) * k);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    private static int lighten(int argb, float k) {
        int r = (argb >> 16) & 255, gr = (argb >> 8) & 255, b = argb & 255;
        r += (int) ((255 - r) * k);
        gr += (int) ((255 - gr) * k);
        b += (int) ((255 - b) * k);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    // ---------- géométrie : secteurs d'anneau en quads (pipeline GUI, sans texture) ----------

    private static final class Mesh {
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
