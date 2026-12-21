package fr.scaddons.hud;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

/**
 * Thème global : remplace, au moment du dessin, les couleurs de la charte SpaceCraft.
 * Les couleurs de SpaceCraft sont des constantes copiées dans chaque classe par le compilateur : on ne peut pas les changer
 * à la source, on les reconnaît donc à leur valeur exacte (listes relevées dans le code de la 0.2.0 et de nos addons).
 */
public final class Theme {
    public static final int DEF_ACCENT = 0xFFB000;
    public static final int DEF_BG = 0x2B3036;
    public static final int DEF_ALPHA = 0xC0;

    /** Famille de l'accent ambre (FFB000 = référence). */
    private static final IntSet ACCENT = set(0x7A5A12, 0xC88647, 0xE8A06A, 0xE8B04A, 0xF0A030, 0xFF7A20, 0xFF9A2E, 0xFF9A3C,
        0xFFB000, 0xFFD27A, 0xFFD36A);
    /** Famille du fond ardoise (2B3036 = référence). */
    private static final IntSet SLATE = set(0x101214, 0x121417, 0x14171B, 0x15181B, 0x151820, 0x181B1F, 0x1B1F24, 0x20252B,
        0x22262B, 0x262A30, 0x2A2F38, 0x2B3036, 0x3A3F46, 0x434A53, 0x4E5662, 0x59616B);

    private static int accent = DEF_ACCENT;
    private static int bg = DEF_BG;
    private static int alpha = DEF_ALPHA;
    private static final Int2IntOpenHashMap CACHE = new Int2IntOpenHashMap();

    private Theme() {
    }

    private static IntSet set(int... v) {
        IntSet s = new IntOpenHashSet();
        for (int i : v) s.add(i);
        return s;
    }

    public static int accent() { return accent; }
    public static int bg() { return bg; }
    public static int alpha() { return alpha; }

    public static void set(int newAccent, int newBg, int newAlpha) {
        accent = newAccent & 0xFFFFFF;
        bg = newBg & 0xFFFFFF;
        alpha = Math.max(0, Math.min(255, newAlpha));
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    public static boolean isDefault() {
        return accent == DEF_ACCENT && bg == DEF_BG && alpha == DEF_ALPHA;
    }

    /** Couleur ARGB du thème pour une couleur ARGB de SpaceCraft (inchangée si elle n'est pas de la charte). */
    public static int map(int argb) {
        if (isDefault()) return argb;
        int rgb = argb & 0xFFFFFF;
        int a = argb >>> 24;
        boolean acc = ACCENT.contains(rgb);
        boolean slate = !acc && SLATE.contains(rgb);
        if (!acc && !slate) return argb;
        int out;
        synchronized (CACHE) {
            if (CACHE.containsKey(rgb)) {
                out = CACHE.get(rgb);
            } else {
                out = acc ? shift(rgb, DEF_ACCENT, accent, false) : shift(rgb, DEF_BG, bg, true);
                CACHE.put(rgb, out);
            }
        }
        if (slate && alpha != DEF_ALPHA) {
            a = Math.max(0, Math.min(255, Math.round(a * alpha / (float) DEF_ALPHA)));
        }
        return a << 24 | out;
    }

    /** Déplace une couleur de la famille de `ref` vers `target` en gardant ses écarts (teinte, saturation, luminosité). */
    private static int shift(int rgb, int ref, int target, boolean additiveValue) {
        if (ref == target) return rgb;
        float[] c = hsv(rgb), r = hsv(ref), t = hsv(target);
        float h = t[0] + (c[0] - r[0]);
        float s = r[1] > 0.01F ? t[1] * c[1] / r[1] : t[1];
        float v = additiveValue ? t[2] + (c[2] - r[2]) : (r[2] > 0.01F ? t[2] * c[2] / r[2] : t[2]);
        return rgb(h, clamp(s), clamp(v));
    }

    private static float clamp(float f) {
        return Math.max(0F, Math.min(1F, f));
    }

    static float[] hsv(int rgb) {
        float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, b = (rgb & 255) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = 0F;
        if (d > 0F) {
            if (max == r) h = ((g - b) / d) / 6F;
            else if (max == g) h = ((b - r) / d + 2F) / 6F;
            else h = ((r - g) / d + 4F) / 6F;
            if (h < 0F) h += 1F;
        }
        return new float[] {h, max == 0F ? 0F : d / max, max};
    }

    static int rgb(float h, float s, float v) {
        h = h - (float) Math.floor(h);
        float h6 = h * 6F;
        int i = (int) Math.floor(h6) % 6;
        float f = h6 - (float) Math.floor(h6);
        float p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
        float r, g, b;
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }

    public static String hex(int rgb) {
        return String.format("%06X", rgb & 0xFFFFFF);
    }

    /** "#3fa9f5", "3FA9F5" ou "3af" -> couleur, sinon -1. */
    public static int parse(String s) {
        if (s == null) return -1;
        s = s.strip();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() == 3) s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
        if (s.length() != 6) return -1;
        try {
            return Integer.parseInt(s, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
