package fr.scaddons.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2f;

/**
 * Enregistre les ordres de dessin d'un panneau SpaceCraft au lieu de les exécuter (appelé par les mixins), pour les rejouer
 * ensuite ligne par ligne à une autre place.
 */
public final class Recorder {
    public static final int FILL = 0;
    public static final int TEXT_STRING = 1;
    public static final int TEXT_COMPONENT = 2;
    public static final int TEXT_SEQUENCE = 3;

    public record Op(int type, int x0, int y0, int x1, int y1, int color, Font font, Object content, boolean shadow, Matrix3x2f pose) {
    }

    /** before = nombre d'ordres dessinés avant le cadre (viseur de la caméra). */
    public record PanelCap(int x0, int y0, int height, Component title, Matrix3x2f pose, int before) {
    }

    private static boolean active;
    private static final List<Op> OPS = new ArrayList<>();
    private static PanelCap panel;
    /** Second cadre dessiné par le même élément (bouclier, sous VAISSEAU) : gardé à part. */
    private static boolean inSub;
    private static final List<Op> SUB_OPS = new ArrayList<>();
    private static PanelCap subPanel;

    private Recorder() {
    }

    public static void start() {
        active = true;
        OPS.clear();
        panel = null;
        inSub = false;
        SUB_OPS.clear();
        subPanel = null;
    }

    public static void stop() {
        active = false;
    }

    public static void sub(boolean on) {
        inSub = active && on;
    }

    public static List<Op> subOps() {
        return SUB_OPS;
    }

    public static PanelCap subPanel() {
        return subPanel;
    }

    public static List<Op> ops() {
        return OPS;
    }

    public static PanelCap panel() {
        return panel;
    }

    public static boolean fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        if (!active) return false;
        (inSub ? SUB_OPS : OPS).add(new Op(FILL, x0, y0, x1, y1, color, null, null, false, new Matrix3x2f(g.pose())));
        return true;
    }

    public static boolean text(GuiGraphicsExtractor g, int type, Font font, Object content, int x, int y, int color, boolean shadow) {
        if (!active) return false;
        (inSub ? SUB_OPS : OPS).add(new Op(type, x, y, x, y, color, font, content, shadow, new Matrix3x2f(g.pose())));
        return true;
    }

    public static boolean panel(GuiGraphicsExtractor g, int x0, int y0, int height, Component title) {
        if (!active) return false;
        if (inSub) {
            if (subPanel == null) subPanel = new PanelCap(x0, y0, height, title, new Matrix3x2f(g.pose()), 0);
        } else if (panel == null) panel = new PanelCap(x0, y0, height, title, new Matrix3x2f(g.pose()), OPS.size());
        return true;
    }

    /** Rejoue un ordre avec la pose donnée. */
    public static void replay(GuiGraphicsExtractor g, Op op) {
        switch (op.type()) {
            case FILL -> g.fill(op.x0(), op.y0(), op.x1(), op.y1(), op.color());
            case TEXT_STRING -> g.text(op.font(), (String) op.content(), op.x0(), op.y0(), op.color(), op.shadow());
            case TEXT_COMPONENT -> g.text(op.font(), (Component) op.content(), op.x0(), op.y0(), op.color(), op.shadow());
            case TEXT_SEQUENCE -> g.text(op.font(), (net.minecraft.util.FormattedCharSequence) op.content(), op.x0(), op.y0(), op.color(), op.shadow());
            default -> {
            }
        }
    }
}
