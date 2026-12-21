package fr.scaddons.hud;

/** Le thème ne s'applique que pendant le dessin des éléments SpaceCraft (HUD et écrans) : compteur d'imbrication. */
public final class ThemeCtx {
    private static int depth;
    /** Vrai pendant le dessin des nuanciers (vraies couleurs). */
    private static boolean bypass;

    public static void bypass(boolean on) { bypass = on; }

    private ThemeCtx() {
    }

    public static void push() { depth++; }

    public static void pop() { if (depth > 0) depth--; }

    public static void reset() { depth = 0; }

    public static boolean active() { return depth > 0 && !bypass; }

    public static int map(int argb) {
        return depth > 0 && !bypass ? Theme.map(argb) : argb;
    }

    /** Écrans concernés : ceux de SpaceCraft et de nos addons. */
    public static boolean themed(Object screen) {
        String n = screen.getClass().getName();
        return n.startsWith("com.spacecraft.") || n.startsWith("fr.scaddons.");
    }
}
