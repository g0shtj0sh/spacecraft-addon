package fr.scaddons.hud;

import java.util.HashMap;
import java.util.Map;

/** Où chaque panneau a été dessiné à l'image courante (pour l'éditeur et l'empilement). */
public final class Layout {
    public record Rect(float x, float y, float w, float h, long frame) {
        public boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        public float bottom() {
            return y + h;
        }
    }

    private static final Map<String, Rect> DRAWN = new HashMap<>();
    /** Boîte d'origine (sans notre transformation) des éléments MOVABLE, pour le point d'ancrage de l'échelle. */
    private static final Map<String, Rect> BASE = new HashMap<>();
    private static long frame;

    private Layout() {
    }

    public static void newFrame() {
        frame++;
    }

    public static long frame() {
        return frame;
    }

    public static void drawn(String id, float x, float y, float w, float h) {
        DRAWN.put(id, new Rect(x, y, w, h, frame));
    }

    public static void base(String id, float x, float y, float w, float h) {
        BASE.put(id, new Rect(x, y, w, h, frame));
    }

    public static Rect base(String id) {
        return BASE.get(id);
    }

    /** Boîte dessinée à cette image (ou la précédente), sinon null. */
    public static Rect current(String id) {
        Rect r = DRAWN.get(id);
        return r != null && frame - r.frame() <= 1 ? r : null;
    }
}
