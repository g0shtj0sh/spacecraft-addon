package fr.scaddons.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/** Mesure la boîte (coordonnées de l'image au moment de start()) de ce qu'un élément dessine, sans rien changer au dessin. */
public final class Bounds {
    private static boolean active;
    private static float minX, minY, maxX, maxY;
    /** Repère et taille d'écran au départ : SpaceCraft change l'échelle pendant le dessin (ModUiScale). */
    private static Matrix3x2f from = new Matrix3x2f();
    private static int sw, sh;

    private Bounds() {
    }

    public static void start(GuiGraphicsExtractor g) {
        active = true;
        from = new Matrix3x2f(g.pose()).invert();
        sw = g.guiWidth();
        sh = g.guiHeight();
        minX = minY = Float.MAX_VALUE;
        maxX = maxY = -Float.MAX_VALUE;
    }

    public static boolean stop() {
        active = false;
        return minX <= maxX;
    }

    public static float minX() { return minX; }
    public static float minY() { return minY; }
    public static float maxX() { return maxX; }
    public static float maxY() { return maxY; }

    public static void add(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1) {
        if (!active) return;
        Matrix3x2f pose = new Matrix3x2f(from).mul(g.pose());
        Vector2f a = pose.transformPosition(Math.min(x0, x1), Math.min(y0, y1), new Vector2f());
        Vector2f b = pose.transformPosition(Math.max(x0, x1), Math.max(y0, y1), new Vector2f());
        // pas de plein écran (voiles d'alerte) dans la boîte
        if (Math.abs(b.x - a.x) >= sw - 1 && Math.abs(b.y - a.y) >= sh - 1) return;
        minX = Math.min(minX, Math.min(a.x, b.x));
        minY = Math.min(minY, Math.min(a.y, b.y));
        maxX = Math.max(maxX, Math.max(a.x, b.x));
        maxY = Math.max(maxY, Math.max(a.y, b.y));
    }

    public static boolean active() {
        return active;
    }
}
