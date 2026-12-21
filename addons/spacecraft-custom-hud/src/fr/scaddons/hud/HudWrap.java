package fr.scaddons.hud;

import com.spacecraft.client.hud.ModHud;
import fr.scaddons.hud.client.EditorScreen;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/** Enveloppe les éléments du HUD SpaceCraft : position, échelle, masquage, lignes, infos ajoutées, thème. */
public final class HudWrap {
    // Charte des panneaux SpaceCraft (mêmes valeurs que HudPalette : le thème les remplace au dessin).
    public static final int PANEL = 0xC02B3036;
    public static final int PANEL_INSET = 0xD022262B;
    public static final int EDGE = 0xFF59616B;
    public static final int AMBER = 0xFFFFB000;
    public static final int AMBER_DIM = 0xFF7A5A12;
    public static final int LABEL = 0xFF8D97A1;
    public static final int WIDTH = 150;

    private HudWrap() {
    }

    public static void install() {
        HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath("sc_custom_hud", "frame_start"), (g, dt) -> {
            ThemeCtx.reset();
            Layout.newFrame();
        });
        int ok = 0;
        for (Panels.Def def : Panels.BUILTIN) {
            if (def.element() == null) continue;
            try {
                if (def == Panels.CONSTRUCTION) {
                    // un seul élément SpaceCraft, deux panneaux : outil de build / soudeuse-meuleuse
                    HudElementRegistry.replaceElement(def.element(), orig -> (g, dt) -> render(g, dt, constructionDef(), orig));
                } else if (def == Panels.TOOLBAR) {
                    // barre d'objets (remplacée par la barre d'outils SpaceCraft dans un siège) : thème, et mise en page si barre du siège
                    HudElementRegistry.replaceElement(def.element(), orig -> (g, dt) -> {
                        if (seatToolbar()) {
                            render(g, dt, def, orig);
                            return;
                        }
                        ThemeCtx.push();
                        try {
                            orig.extractRenderState(g, dt);
                        } finally {
                            ThemeCtx.pop();
                        }
                    });
                } else {
                    HudElementRegistry.replaceElement(def.element(), orig -> (g, dt) -> render(g, dt, def, orig));
                }
                ok++;
            } catch (Exception e) {
                CustomHud.LOG.warn("[SpaceCraft Custom HUD] élément {} introuvable : {}", def.element(), e.getMessage());
            }
        }
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("sc_custom_hud", "custom"), HudWrap::renderCustom);
        CustomHud.LOG.info("[SpaceCraft Custom HUD] {} éléments du HUD SpaceCraft pris en charge", ok);
    }

    /** Soudeuse ou meuleuse en main : le panneau « construction » de SpaceCraft montre le bloc visé (réglé à part). */
    private static Panels.Def constructionDef() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return Panels.CONSTRUCTION;
        Object item = mc.player.getMainHandItem().getItem();
        return item instanceof com.spacecraft.content.item.WelderItem || item instanceof com.spacecraft.content.item.GrinderItem
            ? Panels.CHANTIER : Panels.CONSTRUCTION;
    }

    private static boolean seatToolbar() {
        try {
            return com.spacecraft.client.logic.ClientToolbar.active() && com.spacecraft.client.logic.ClientToolbar.toolbar() != null && !ModHud.hidden();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Pendant l'éditeur, les éléments « outil en main » de SpaceCraft ne se dessinent que sans écran ouvert :
     *  on leur fait croire qu'aucun écran n'est ouvert (mixin sur Gui.screen()), le temps de leur dessin seulement. */
    public static boolean pretendNoScreen;

    static boolean editing() {
        return Minecraft.getInstance().gui.screen() instanceof EditorScreen;
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker dt, Panels.Def def, HudElement orig) {
        HudConfig.PanelCfg cfg = HudConfig.get().peek(def.id());
        if (cfg.masque && !editing()) return;
        // marqueurs GPS : couleur = type d'émetteur (Balise orange, Antenne cyan) -> jamais retouchée par le thème
        if (def.kind() == Panels.Kind.HIDE_ONLY && "gps".equals(def.id())) {
            orig.extractRenderState(g, dt);
            return;
        }
        boolean themed = def != Panels.MESSAGES;
        if (themed) ThemeCtx.push();
        boolean ed = editing();
        if (ed) pretendNoScreen = true;
        try {
            switch (def.kind()) {
                case PANEL -> renderPanel(g, dt, def, orig, cfg);
                case MOVABLE -> renderMovable(g, dt, def, orig, cfg);
                default -> orig.extractRenderState(g, dt);
            }
        } finally {
            pretendNoScreen = false;
            if (themed) ThemeCtx.pop();
        }
    }

    // ---------- panneaux à lignes (SUIT, VAISSEAU, SIÈGE) ----------

    private static void renderPanel(GuiGraphicsExtractor g, DeltaTracker dt, Panels.Def def, HudElement orig, HudConfig.PanelCfg cfg) {
        Recorder.start();
        try {
            orig.extractRenderState(g, dt);
        } finally {
            Recorder.stop();
        }
        Recorder.PanelCap cap = Recorder.panel();
        List<Recorder.Op> ops = new ArrayList<>(Recorder.ops());
        if (cap == null) {
            for (Recorder.Op op : ops) replayAt(g, op, op.pose());
            return;
        }
        Matrix3x2f p0 = new Matrix3x2f(g.pose());
        Matrix3x2f p0inv = new Matrix3x2f(p0).invert();
        Vector2f origin = new Matrix3x2f(p0inv).mul(cap.pose()).transformPosition(cap.x0(), cap.y0(), new Vector2f());
        float px0 = origin.x, py0 = origin.y;

        // ranger chaque ordre dans sa ligne (lignes de 10 px sous le titre)
        int n = ops.size();
        int[] rowOf = new int[n];
        Matrix3x2f[] local = new Matrix3x2f[n];
        Map<Integer, String> ids = new HashMap<>();
        int maxRow = -1;
        for (int i = 0; i < n; i++) {
            Recorder.Op op = ops.get(i);
            local[i] = new Matrix3x2f(p0inv).mul(op.pose());
            Vector2f v = local[i].transformPosition(op.x0(), op.y0(), new Vector2f());
            int k = (int) Math.floor((v.y - (py0 + 17) + 2) / 10F);
            rowOf[i] = k;
            maxRow = Math.max(maxRow, k);
            if (op.type() == Recorder.TEXT_COMPONENT && Math.abs(v.x - (px0 + 5)) < 3 && op.content() instanceof Component c) {
                String id = rowId(def, c);
                if (id != null) ids.putIfAbsent(k, id);
            }
        }
        boolean[] present = new boolean[maxRow + 1];
        for (int k : rowOf) if (k >= 0) present[k] = true;
        int[] newIndex = new int[maxRow + 1];
        int visible = 0;
        for (int k = 0; k <= maxRow; k++) {
            newIndex[k] = -1;
            if (!present[k]) continue;
            String id = ids.get(k);
            if (id != null && cfg.lignesMasquees.contains(id)) continue;
            newIndex[k] = visible++;
        }
        List<String> infos = cfg.infos;
        int rows = visible + infos.size();
        int height = 22 + rows * 10;

        float s = scale(cfg);
        float x, y;
        if (cfg.deplace) {
            x = cfg.x;
            y = cfg.y;
        } else {
            x = px0;
            y = py0;
            if (def != Panels.SUIT) y = stackedY(py0);
        }
        x = clamp(x, 0, g.guiWidth() - WIDTH * s);
        y = clamp(y, 0, g.guiHeight() - height * s);

        Font font = Minecraft.getInstance().font;
        g.pose().pushMatrix();
        try {
            Matrix3x2f w = new Matrix3x2f(p0).translate(x, y).scale(s);
            g.pose().set(w);
            frame(g, font, 0, 0, WIDTH, height, cap.title());
            for (int i = 0; i < n; i++) {
                int k = rowOf[i];
                float dy;
                if (k < 0) {
                    dy = 0;
                } else if (newIndex[k] < 0) {
                    continue;
                } else {
                    dy = (newIndex[k] - k) * 10F;
                }
                g.pose().set(new Matrix3x2f(w).translate(-px0, -py0 + dy).mul(local[i]));
                Recorder.replay(g, ops.get(i));
            }
            g.pose().set(w);
            infoRows(g, font, infos, 17 + visible * 10);
        } finally {
            g.pose().popMatrix();
        }
        Layout.drawn(def.id(), x, y, WIDTH * s, height * s);
    }

    /** SpaceCraft empile VAISSEAU/SIÈGE sous SUIT : on suit la vraie hauteur de SUIT (lignes masquées, échelle). */
    private static float stackedY(float original) {
        HudConfig.PanelCfg suit = HudConfig.get().peek("suit");
        if (suit.deplace) return 6;
        if (suit.masque && !editing()) return 6;
        Layout.Rect r = Layout.current("suit");
        return r != null ? r.bottom() + 4 : 6;
    }

    private static String rowId(Panels.Def def, Component c) {
        if (!(c.getContents() instanceof TranslatableContents tc)) return null;
        String key = tc.getKey();
        if (key.startsWith("hud.spacecraft.room.")) return "room";
        if (def.prefix() != null && key.startsWith(def.prefix())) return key.substring(def.prefix().length());
        return null;
    }

    private static void replayAt(GuiGraphicsExtractor g, Recorder.Op op, Matrix3x2f pose) {
        g.pose().pushMatrix();
        try {
            g.pose().set(pose);
            Recorder.replay(g, op);
        } finally {
            g.pose().popMatrix();
        }
    }

    /** Cadre d'un panneau, au style de SpaceCraft. */
    public static void frame(GuiGraphicsExtractor g, Font font, int x0, int y0, int w, int h, Component title) {
        g.fill(x0, y0, x0 + w, y0 + h, PANEL);
        g.outline(x0, y0, w, h, EDGE);
        g.fill(x0 + 1, y0 + 1, x0 + w - 1, y0 + 12, PANEL_INSET);
        g.fill(x0 + 1, y0 + 12, x0 + w - 1, y0 + 13, AMBER_DIM);
        g.fill(x0 + 1, y0 + 1, x0 + 3, y0 + 12, AMBER);
        g.text(font, title, x0 + 6, y0 + 3, AMBER, false);
    }

    private static void infoRows(GuiGraphicsExtractor g, Font font, List<String> infos, int y) {
        for (String id : infos) {
            String label = InfoRows.label(id);
            String value = InfoRows.value(id);
            int max = WIDTH - 10 - font.width(label) - 6;
            if (font.width(value) > max) value = font.plainSubstrByWidth(value, max);
            g.text(font, label, 5, y, LABEL, false);
            g.text(font, value, WIDTH - 5 - font.width(value), y, AMBER, false);
            y += 10;
        }
    }

    // ---------- autres éléments (déplacer + échelle) ----------

    private static void renderMovable(GuiGraphicsExtractor g, DeltaTracker dt, Panels.Def def, HudElement orig, HudConfig.PanelCfg cfg) {
        Layout.Rect base = Layout.base(def.id());
        float dx = cfg.deplace ? cfg.x : 0, dy = cfg.deplace ? cfg.y : 0, s = scale(cfg);
        float ax = base != null ? base.x() : 0, ay = base != null ? base.y() : 0;
        g.pose().pushMatrix();
        Bounds.start();
        try {
            g.pose().translate(dx + ax, dy + ay);
            g.pose().scale(s);
            g.pose().translate(-ax, -ay);
            orig.extractRenderState(g, dt);
        } finally {
            boolean any = Bounds.stop();
            g.pose().popMatrix();
            if (any) {
                float x0 = Bounds.minX(), y0 = Bounds.minY(), w = Bounds.maxX() - x0, h = Bounds.maxY() - y0;
                Layout.drawn(def.id(), x0, y0, w, h);
                Layout.base(def.id(), (x0 - dx - ax) / s + ax, (y0 - dy - ay) / s + ay, w / s, h / s);
            }
        }
    }

    // ---------- panneaux « INFOS » ajoutés ----------

    private static void renderCustom(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden() || ModHud.hidden()) return;
        boolean editing = editing();
        Font font = mc.font;
        int index = 0;
        ThemeCtx.push();
        try {
            for (Map.Entry<String, String> e : HudConfig.get().nouveaux.entrySet()) {
                HudConfig.PanelCfg cfg = HudConfig.get().peek(e.getKey());
                int i = index++;
                if (cfg.masque && !editing) continue;
                int height = 22 + Math.max(1, cfg.infos.size()) * 10;
                float s = scale(cfg);
                float x = cfg.deplace ? cfg.x : g.guiWidth() - 6 - WIDTH * s;
                float y = cfg.deplace ? cfg.y : 6 + i * 12 * s;
                x = clamp(x, 0, g.guiWidth() - WIDTH * s);
                y = clamp(y, 0, g.guiHeight() - height * s);
                g.pose().pushMatrix();
                try {
                    g.pose().translate(x, y);
                    g.pose().scale(s);
                    String title = e.getValue() == null || e.getValue().isBlank() ? "INFOS" : e.getValue();
                    frame(g, font, 0, 0, WIDTH, height, Component.literal(title));
                    if (cfg.infos.isEmpty()) {
                        g.text(font, Component.translatable("sc_custom_hud.editor.empty_panel"), 5, 17, LABEL, false);
                    } else {
                        infoRows(g, font, cfg.infos, 17);
                    }
                } finally {
                    g.pose().popMatrix();
                }
                Layout.drawn(e.getKey(), x, y, WIDTH * s, height * s);
            }
        } finally {
            ThemeCtx.pop();
        }
    }

    // ---------- outils ----------

    public static float scale(HudConfig.PanelCfg cfg) {
        return clamp(cfg.echelle <= 0 ? 1F : cfg.echelle, 0.5F, 3F);
    }

    static float clamp(float v, float min, float max) {
        return max < min ? min : Math.max(min, Math.min(max, v));
    }
}
