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

        public float right() {
            return x + w;
        }
    }

    private static final Map<String, Rect> DRAWN = new HashMap<>();
    /** Boîte d'origine (sans notre transformation) des éléments MOVABLE, pour le point d'ancrage de l'échelle. */
    private static final Map<String, Rect> BASE = new HashMap<>();
    /** Ordre de dessin en jeu (du dessous vers le dessus) et heure du dernier dessin de chaque panneau. */
    private static final Map<String, Integer> ORDER = new HashMap<>();
    private static final Map<String, Long> SEEN = new HashMap<>();
    private static int seq;
    private static long frame;

    private Layout() {
    }

    public static void newFrame() {
        frame++;
        seq = 0;
    }

    public static long frame() {
        return frame;
    }

    public static void drawn(String id, float x, float y, float w, float h) {
        DRAWN.put(id, new Rect(x, y, w, h, frame));
        SEEN.put(id, System.currentTimeMillis());
    }

    /** Appelé au moment où SpaceCraft dessine l'élément, même si l'éditeur le dessine plus tard (panneau saisi au-dessus). */
    public static void touch(String id) {
        ORDER.put(id, seq++);
    }

    public static int order(String id) {
        return ORDER.getOrDefault(id, -1);
    }

    /** Dessiné il y a moins d'une seconde : une alerte qui clignote reste « affichée » entre deux éclats. */
    public static boolean recent(String id) {
        Long t = SEEN.get(id);
        return t != null && System.currentTimeMillis() - t < 1000;
    }

    public static void base(String id, float x, float y, float w, float h) {
        BASE.put(id, new Rect(x, y, w, h, frame));
    }

    public static Rect base(String id) {
        return BASE.get(id);
    }

    /** Dernière boîte dessinée il y a moins d'une seconde (tolère une image sautée, un clignotement), sinon null. */
    public static Rect last(String id) {
        return recent(id) ? DRAWN.get(id) : null;
    }

    /** Boîte dessinée à cette image (ou la précédente), sinon null. */
    public static Rect current(String id) {
        Rect r = DRAWN.get(id);
        return r != null && frame - r.frame() <= 1 ? r : null;
    }
}
