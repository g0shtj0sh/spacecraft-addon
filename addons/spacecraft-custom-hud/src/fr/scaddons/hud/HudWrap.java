package fr.scaddons.hud;

import com.spacecraft.client.ModUiScale;
import com.spacecraft.client.hud.HudPalette;
import com.spacecraft.client.hud.ModHud;
import fr.scaddons.hud.client.EditorScreen;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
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
            onTop = null;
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
            // même condition que ToolbarHud : pendant une session à distance, la barre s'affiche même vide
            return com.spacecraft.client.logic.ClientToolbar.shown() != null && !ModHud.hidden();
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
        if (cfg.masque && !editing() && def != Panels.CAMERA) return; // caméra masquée : son viseur reste
        Layout.touch(def.id());
        if (def.movable() && raised(def.id())) {
            onTop = top -> renderNow(top, dt, def, orig, HudConfig.get().peek(def.id())); // réglage relu : il vient peut-être de changer
            return;
        }
        renderNow(g, dt, def, orig, cfg);
    }

    /** Éditeur : panneau sélectionné ou saisi, dessiné par l'éditeur après tous les autres (au-dessus). */
    private static Consumer<GuiGraphicsExtractor> onTop;

    private static boolean raised(String id) {
        return Minecraft.getInstance().gui.screen() instanceof EditorScreen e && e.isRaised(id);
    }

    public static void drawOnTop(GuiGraphicsExtractor g) {
        Consumer<GuiGraphicsExtractor> r = onTop;
        onTop = null;
        if (r != null) r.accept(g);
    }

    private static void renderNow(GuiGraphicsExtractor g, DeltaTracker dt, Panels.Def def, HudElement orig, HudConfig.PanelCfg cfg) {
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
                case MOVABLE -> {
                    if (def == Panels.CAMERA) renderCamera(g, dt, def, orig, cfg);
                    else renderMovable(g, dt, def, orig, cfg);
                }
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
        Recorder.PanelCap sub = Recorder.subPanel();
        List<Recorder.Op> subOps = new ArrayList<>(Recorder.subOps());
        if (cap == null) {
            for (Recorder.Op op : ops) replayAt(g, op, op.pose());
            return;
        }
        Matrix3x2f p0 = new Matrix3x2f(g.pose());
        Matrix3x2f p0inv = new Matrix3x2f(p0).invert();
        // SpaceCraft dessine son HUD à la taille choisie dans ses options (ModUiScale) : k = ce rapport. Les lignes se rangent
        // dans les unités du panneau (10 px par ligne), la place se calcule dans celles de l'écran.
        Matrix3x2f panelPose = new Matrix3x2f(p0inv).mul(cap.pose());
        Matrix3x2f capInv = new Matrix3x2f(cap.pose()).invert();
        float k0 = panelPose.m00;
        Vector2f origin = panelPose.transformPosition(cap.x0(), cap.y0(), new Vector2f());
        float px0 = cap.x0(), py0 = cap.y0();

        // ranger chaque ordre dans sa ligne (lignes de 10 px sous le titre)
        int n = ops.size();
        int[] rowOf = new int[n];
        Matrix3x2f[] local = new Matrix3x2f[n];
        Map<Integer, String> ids = new HashMap<>();
        int maxRow = -1;
        for (int i = 0; i < n; i++) {
            Recorder.Op op = ops.get(i);
            local[i] = new Matrix3x2f(capInv).mul(op.pose());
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

        float s = scale(cfg) * k0;
        float x, y;
        if (cfg.deplace) {
            x = cfg.x;
            y = cfg.y;
        } else {
            x = origin.x;
            y = origin.y;
            if (def != Panels.SUIT) y = stackedY(k0);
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
        if (sub != null) drawSub(g, font, p0, capInv, sub, subOps, cfg.deplace, x, y, height, s, k0);
    }

    /** Panneau du bouclier : même échelle que VAISSEAU, à côté de lui où qu'il soit posé. */
    private static void drawSub(GuiGraphicsExtractor g, Font font, Matrix3x2f p0, Matrix3x2f capInv, Recorder.PanelCap sub,
                                List<Recorder.Op> ops, boolean moved, float x, float y, int height, float s, float k) {
        float top = (com.spacecraft.client.remote.ClientRemoteView.hasSession() ? com.spacecraft.client.remote.RemoteHud.bottom() + SUB_GAP
            : HudPalette.MARGIN) * k;
        float[] at = subPlace(moved, x, y, height, sub.height(), s, k, top, g.guiWidth(), g.guiHeight());
        Matrix3x2f w = new Matrix3x2f(p0).translate(at[0], at[1]).scale(s).translate(-sub.x0(), -sub.y0());
        g.pose().pushMatrix();
        try {
            g.pose().set(new Matrix3x2f(w).mul(new Matrix3x2f(capInv).mul(sub.pose())));
            HudPalette.panel(g, font, sub.x0(), sub.y0(), sub.height(), sub.title());
            for (Recorder.Op op : ops) {
                g.pose().set(new Matrix3x2f(w).mul(new Matrix3x2f(capInv).mul(op.pose())));
                Recorder.replay(g, op);
            }
        } finally {
            g.pose().popMatrix();
        }
    }

    private static final int SUB_GAP = 4;
    /** Bas de l'écran laissé libre par SpaceCraft (barre d'objets, cœurs, bulles). */
    private static final int VITALS = 50;

    /**
     * Coin haut-gauche du panneau du bouclier. Comme SpaceCraft : sous VAISSEAU, sinon à sa droite en haut de l'écran (top).
     * VAISSEAU déplacé par le joueur : dessous, sinon dessus, sinon à côté.
     */
    public static float[] subPlace(boolean moved, float x, float y, int height, int subHeight, float s, float k, float top, int sw, int sh) {
        float w = WIDTH * s, h = subHeight * s, gap = SUB_GAP * s;
        float below = y + height * s + gap;
        if (below + h <= sh - VITALS * k) return new float[] {x, below};
        if (moved && y - gap - h >= 0) return new float[] {x, y - gap - h};
        float side = x + w + gap;
        if (side + w > sw && x - gap - w >= 0) side = x - gap - w;
        return new float[] {clamp(side, 0, sw - w), clamp(moved ? y : top, 0, sh - h)};
    }

    /** SpaceCraft empile VAISSEAU/SIÈGE sous SUIT : on suit la vraie hauteur de SUIT (lignes masquées, échelle). */
    private static float stackedY(float k) {
        HudConfig.PanelCfg suit = HudConfig.get().peek("suit");
        if (suit.masque && !editing()) return 6 * k;
        Layout.Rect r = Layout.current("suit");
        if (r == null) return 6 * k;
        // SUIT posé ailleurs par le joueur : les autres ne bougent pas, sa place d'origine reste comptée
        return suit.deplace ? 6 * k + r.h() / scale(suit) + 4 * k : r.bottom() + 4 * k;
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
        float s = scale(cfg);
        if (!cfg.deplace && s == 1F) {
            Bounds.start(g);
            boolean any = false;
            try {
                orig.extractRenderState(g, dt);
            } finally {
                any = Bounds.stop();
            }
            if (any) {
                float bx = left(def, g), w = right(def, g) - bx, h = Bounds.maxY() - Bounds.minY();
                Layout.base(def.id(), bx, Bounds.minY(), w, h);
                Layout.drawn(def.id(), bx, Bounds.minY(), w, h);
            }
            return;
        }
        // boîte d'origine mesurée à cette image même (dessin à blanc) : aucun retard quand le contenu change de taille
        GuiGraphicsExtractor blank = new GuiGraphicsExtractor(Minecraft.getInstance(), new GuiRenderState(), 0, 0);
        Bounds.start(blank);
        boolean any = false;
        try {
            orig.extractRenderState(blank, dt);
        } finally {
            any = Bounds.stop();
        }
        if (!any) return;
        float bx = left(def, g), by = Bounds.minY(), w = right(def, g) - bx, h = Bounds.maxY() - by;
        Layout.base(def.id(), bx, by, w, h);
        Layout.Rect r = place(def, cfg, bx, by, w * s, h * s, g.guiWidth(), g.guiHeight());
        g.pose().pushMatrix();
        try {
            g.pose().translate(r.x(), r.y());
            g.pose().scale(s);
            g.pose().translate(-bx, -by);
            orig.extractRenderState(g, dt);
        } finally {
            g.pose().popMatrix();
        }
        Layout.drawn(def.id(), r.x(), r.y(), r.w(), r.h());
    }

    /** Barre du siège : son numéro (« 2/6 », 0.4.0) dépasse à gauche seulement. Boîte rendue symétrique autour du centre de l'écran,
     *  pour que les places déjà réglées ne bougent pas et que la barre ne saute pas quand un long libellé s'affiche. */
    private static float left(Panels.Def def, GuiGraphicsExtractor g) {
        return def == Panels.TOOLBAR ? Math.min(Bounds.minX(), g.guiWidth() - Bounds.maxX()) : Bounds.minX();
    }

    private static float right(Panels.Def def, GuiGraphicsExtractor g) {
        return def == Panels.TOOLBAR ? Math.max(Bounds.maxX(), g.guiWidth() - Bounds.minX()) : Bounds.maxX();
    }

    /** Vue d'une caméra : un seul élément SpaceCraft dessine le viseur (au centre, jamais déplacé) puis le panneau (réglable). */
    private static void renderCamera(GuiGraphicsExtractor g, DeltaTracker dt, Panels.Def def, HudElement orig, HudConfig.PanelCfg cfg) {
        Recorder.start();
        try {
            orig.extractRenderState(g, dt);
        } finally {
            Recorder.stop();
        }
        Recorder.PanelCap cap = Recorder.panel();
        List<Recorder.Op> ops = new ArrayList<>(Recorder.ops());
        int before = cap == null ? ops.size() : cap.before();
        for (Recorder.Op op : ops.subList(0, before)) replayAt(g, op, op.pose());
        if (cap == null || cfg.masque && !editing()) return;
        Matrix3x2f p0 = new Matrix3x2f(g.pose());
        Matrix3x2f p0inv = new Matrix3x2f(p0).invert();
        Matrix3x2f panelPose = new Matrix3x2f(p0inv).mul(cap.pose());
        Vector2f o = panelPose.transformPosition(cap.x0(), cap.y0(), new Vector2f());
        float w = WIDTH * panelPose.m00, h = cap.height() * panelPose.m00, s = scale(cfg);
        Layout.base(def.id(), o.x, o.y, w, h);
        Layout.Rect r = place(def, cfg, o.x, o.y, w * s, h * s, g.guiWidth(), g.guiHeight());
        Matrix3x2f move = new Matrix3x2f(p0).translate(r.x(), r.y()).scale(s).translate(-o.x, -o.y).mul(p0inv);
        g.pose().pushMatrix();
        try {
            g.pose().set(new Matrix3x2f(move).mul(cap.pose()));
            HudPalette.panel(g, Minecraft.getInstance().font, cap.x0(), cap.y0(), cap.height(), cap.title());
        } finally {
            g.pose().popMatrix();
        }
        for (Recorder.Op op : ops.subList(before, ops.size())) replayAt(g, op, new Matrix3x2f(move).mul(op.pose()));
        Layout.drawn(def.id(), r.x(), r.y(), r.w(), r.h());
    }

    // ---------- place d'un panneau (jeu et éditeur : même calcul) ----------

    /** Hauteur des cases de la barre du siège, sans le libellé qui apparaît 2 s au-dessus d'elles. */
    private static final int BAR = 23;

    /** Point fixe d'un élément, depuis le haut de sa boîte. Barre du siège : le haut des cases, pour que le libellé ne la pousse pas. */
    private static float anchorY(Panels.Def d, HudConfig.PanelCfg c, float part, float h) {
        return d == Panels.TOOLBAR ? Math.max(0, h - BAR * scale(c)) : part * h;
    }

    /** Boîte à l'écran d'un panneau de taille w x h (échelle comprise) dont la place d'origine est (bx, by). */
    public static Layout.Rect place(Panels.Def d, HudConfig.PanelCfg c, float bx, float by, float w, float h, int sw, int sh) {
        float x = bx, y = by;
        if (c.deplace && d.kind() == Panels.Kind.MOVABLE && !c.absolu) {
            // réglage d'avant la 0.3.1 : décalage, jamais ramené dans l'écran (comme avant)
            return new Layout.Rect(bx + c.x, by + c.y, w, h, -1);
        }
        if (c.deplace) {
            x = c.x;
            y = c.y;
            if (d.kind() == Panels.Kind.MOVABLE) {
                float[] a = Panels.anchor(d.id()), ref = Panels.screenRef(d.id(), sw, sh);
                x = Math.round(ref[0] + c.x - a[0] * w);
                y = Math.round(ref[1] + c.y - anchorY(d, c, a[1], h));
            }
            x = clamp(x, 0, sw - w);
            y = clamp(y, 0, sh - h);
        }
        return new Layout.Rect(x, y, w, h, -1);
    }

    /** Pose un panneau de taille w x h (échelle comprise) avec son coin haut-gauche en (left, top) : l'inverse de place(). */
    public static void moveTo(Panels.Def d, HudConfig.PanelCfg c, float left, float top, float w, float h, int sw, int sh) {
        c.deplace = true;
        c.x = clamp(left, 0, sw - w);
        c.y = clamp(top, 0, sh - h);
        if (d.kind() == Panels.Kind.MOVABLE) {
            float[] a = Panels.anchor(d.id()), ref = Panels.screenRef(d.id(), sw, sh);
            c.absolu = true;
            c.x += a[0] * w - ref[0];
            c.y += anchorY(d, c, a[1], h) - ref[1];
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
                Layout.touch(e.getKey());
                if (raised(e.getKey())) {
                    onTop = top -> {
                        ThemeCtx.push();
                        try {
                            drawCustom(top, font, e.getKey(), e.getValue(), HudConfig.get().peek(e.getKey()), i, height);
                        } finally {
                            ThemeCtx.pop();
                        }
                    };
                    continue;
                }
                drawCustom(g, font, e.getKey(), e.getValue(), cfg, i, height);
            }
        } finally {
            ThemeCtx.pop();
        }
    }

    private static void drawCustom(GuiGraphicsExtractor g, Font font, String id, String name, HudConfig.PanelCfg cfg, int i, int height) {
        float s = scale(cfg) * hudRatio();
        float x = cfg.deplace ? cfg.x : g.guiWidth() - 6 - WIDTH * s;
        float y = cfg.deplace ? cfg.y : 6 + i * 12 * s;
        x = clamp(x, 0, g.guiWidth() - WIDTH * s);
        y = clamp(y, 0, g.guiHeight() - height * s);
        g.pose().pushMatrix();
        try {
            g.pose().translate(x, y);
            g.pose().scale(s);
            String title = name == null || name.isBlank() ? "INFOS" : name;
            frame(g, font, 0, 0, WIDTH, height, Component.literal(title));
            if (cfg.infos.isEmpty()) {
                g.text(font, Component.translatable("sc_custom_hud.editor.empty_panel"), 5, 17, LABEL, false);
            } else {
                infoRows(g, font, cfg.infos, 17);
            }
        } finally {
            g.pose().popMatrix();
        }
        Layout.drawn(id, x, y, WIDTH * s, height * s);
    }

    // ---------- outils ----------

    /** Taille du HUD choisie dans les options de SpaceCraft, par rapport à celle de Minecraft (1 = la même). */
    public static float hudRatio() {
        int hud = ModUiScale.hud();
        if (hud == 0) return 1F;
        Minecraft mc = Minecraft.getInstance();
        return mc.getWindow().calculateScale(hud, mc.isEnforceUnicode()) / (float) ModUiScale.minecraftScale(mc);
    }

    public static float scale(HudConfig.PanelCfg cfg) {
        return clamp(cfg.echelle <= 0 ? 1F : cfg.echelle, 0.5F, 3F);
    }

    static float clamp(float v, float min, float max) {
        return max < min ? min : Math.max(min, Math.min(max, v));
    }
}
