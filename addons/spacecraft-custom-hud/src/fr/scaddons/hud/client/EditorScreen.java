package fr.scaddons.hud.client;

import com.spacecraft.client.logic.LogicButton;
import com.spacecraft.client.logic.LogicUi;
import fr.scaddons.hud.HudConfig;
import fr.scaddons.hud.HudWrap;
import fr.scaddons.hud.InfoRows;
import fr.scaddons.hud.Layout;
import fr.scaddons.hud.Panels;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Mode édition du HUD : écran gris, chaque panneau devient un cadre à déplacer (glisser), agrandir (molette) ou masquer
 * (clic droit). Le volet de droite liste les panneaux, leurs lignes et les infos à ajouter. Les changements sont visibles
 * tout de suite ; Enregistrer les écrit dans config/sc-custom-hud.json, Annuler (Échap) revient à l'état d'avant.
 */
public final class EditorScreen extends Screen {
    private static final String K = "sc_custom_hud.editor.";
    private static final int SIDE_W = 172;
    private static final int PAD = 6;
    private static final int ROW = 11;
    private static final int BTN_H = 12;
    private static final int GAP = 4;
    private static final int GREY = 0x80303338;

    private final HudConfig backup;
    private boolean done;
    private boolean toTheme;
    private boolean sideLeft;
    /** Côté du volet choisi une fois à l'ouverture (à l'opposé du panneau sélectionné), puis laissé au joueur. */
    private boolean sideChosen;
    private @Nullable String selected = "suit";
    private int scroll;
    private int contentHeight;
    private @Nullable EditBox rename;

    // glisser
    private @Nullable String dragId;
    private double dragStartX, dragStartY;
    private float cfgStartX, cfgStartY;

    /** Zones cliquables du volet, refaites à chaque image. */
    private record Hit(int x0, int y0, int x1, int y1, Runnable action) {
        boolean in(double mx, double my) {
            return mx >= x0 && mx < x1 && my >= y0 && my < y1;
        }
    }

    private final List<Hit> hits = new ArrayList<>();

    public EditorScreen() {
        super(Component.translatable(K + "title"));
        this.backup = HudConfig.get().copy();
    }

    private HudConfig cfg() {
        return HudConfig.get();
    }

    // ---------- mise en page ----------

    private int sideX() {
        return this.sideLeft ? PAD : this.width - SIDE_W - PAD;
    }

    private int buttonsTop() {
        return this.height - PAD - 2 * BTN_H - GAP - 6;
    }

    private int listTop() {
        return PAD + 16;
    }

    private int listBottom() {
        Panels.Def d = this.selectedDef();
        return this.buttonsTop() - 6 - (d != null && d.kind() == Panels.Kind.CUSTOM ? BTN_H + 6 : 0);
    }

    @Override
    protected void init() {
        this.toTheme = false;
        if (!this.sideChosen) {
            this.sideChosen = true;
            Panels.Def sd = this.selectedDef();
            Layout.Rect r = sd != null ? this.rectOf(sd) : null;
            if (r != null && r.x() + r.w() / 2F > this.width / 2F) this.sideLeft = true;
        }
        int x = this.sideX() + 6;
        int inner = SIDE_W - 12;
        int third = (inner - 2 * GAP) / 3;
        int rowA = this.buttonsTop();
        int rowB = rowA + BTN_H + GAP;
        this.addRenderableWidget(LogicButton.button(x, rowA, third, BTN_H, Component.translatable(K + "add_panel"), b -> this.addPanel()));
        this.addRenderableWidget(LogicButton.button(x + third + GAP, rowA, third, BTN_H, Component.translatable(K + "theme"),
            b -> {
                this.toTheme = true;
                this.minecraft.gui.setScreen(new ThemeScreen(this));
            }));
        this.addRenderableWidget(LogicButton.button(x + 2 * (third + GAP), rowA, inner - 2 * (third + GAP), BTN_H, Component.translatable(K + "side"),
            b -> {
                this.sideLeft = !this.sideLeft;
                this.sideChosen = true;
                this.rebuildWidgets();
            }));
        this.addRenderableWidget(LogicButton.button(x, rowB, third, BTN_H, Component.translatable(K + "reset"), b -> this.resetLayout()));
        this.addRenderableWidget(LogicButton.button(x + third + GAP, rowB, third, BTN_H, Component.translatable(K + "cancel"), b -> this.cancel()));
        this.addRenderableWidget(LogicButton.button(x + 2 * (third + GAP), rowB, inner - 2 * (third + GAP), BTN_H, Component.translatable(K + "save"),
            b -> this.save()));

        String value = this.rename != null ? this.rename.getValue() : "";
        this.rename = new EditBox(this.font, x, rowA - BTN_H - 6, inner, BTN_H, Component.translatable(K + "rename"));
        this.rename.setMaxLength(24);
        this.rename.setHint(Component.translatable(K + "rename"));
        this.rename.setValue(value);
        this.rename.setResponder(t -> {
            Panels.Def d = this.selectedDef();
            if (d != null && d.kind() == Panels.Kind.CUSTOM) this.cfg().nouveaux.put(d.id(), t.strip().toUpperCase());
        });
        this.addRenderableWidget(this.rename);
        this.syncRename();
    }

    private void syncRename() {
        if (this.rename == null) return;
        Panels.Def d = this.selectedDef();
        boolean custom = d != null && d.kind() == Panels.Kind.CUSTOM;
        this.rename.visible = custom;
        this.rename.active = custom;
        if (custom) {
            String t = this.cfg().nouveaux.getOrDefault(d.id(), "INFOS");
            if (!t.equals(this.rename.getValue())) this.rename.setValue(t);
        }
    }

    private Panels.@Nullable Def selectedDef() {
        return this.selected == null ? null : Panels.byId(this.selected);
    }

    private void select(String id) {
        this.selected = id;
        this.syncRename();
    }

    // ---------- actions ----------

    private void addPanel() {
        int n = 1;
        while (this.cfg().nouveaux.containsKey("infos" + n)) n++;
        String id = "infos" + n;
        this.cfg().nouveaux.put(id, n == 1 ? "INFOS" : "INFOS " + n);
        HudConfig.PanelCfg p = this.cfg().panel(id);
        p.infos.add("xyz");
        p.infos.add("direction");
        this.select(id);
    }

    private void deletePanel(String id) {
        this.cfg().nouveaux.remove(id);
        this.cfg().panneaux.remove(id);
        this.select("suit");
    }

    private void resetLayout() {
        this.cfg().panneaux.clear();
        this.cfg().nouveaux.clear();
        this.select("suit");
    }

    private void cancel() {
        this.done = true;
        HudConfig.set(this.backup);
        this.minecraft.gui.setScreen(null);
    }

    private void save() {
        this.done = true;
        HudConfig.save();
        this.minecraft.gui.setScreen(null);
    }

    @Override
    public void onClose() {
        this.cancel();
    }

    @Override
    public void removed() {
        // fermé autrement (déconnexion…) : on n'enregistre rien
        if (!this.done && !this.toTheme) HudConfig.set(this.backup);
    }

    // ---------- dessin ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, GREY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        this.extractFrames(g, mouseX, mouseY);
        this.extractSide(g, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        String hint = Component.translatable(K + "hint").getString();
        int hx = this.sideLeft ? SIDE_W + 2 * PAD : PAD;
        int maxW = this.width - SIDE_W - 3 * PAD;
        String th = LogicUi.trim(this.font, hint, maxW);
        g.fill(hx - 3, this.height - 15, hx + this.font.width(th) + 3, this.height - 2, 0xC0000000);
        g.text(this.font, th, hx, this.height - 12, LogicUi.TEXT, true);
    }

    /** Rectangle d'un panneau à l'écran : dessiné, sinon fantôme (voir ghostLayout). */
    private Layout.@Nullable Rect rectOf(Panels.Def d) {
        Layout.Rect r = Layout.current(d.id());
        if (r != null) return r;
        return this.ghostLayout().get(d.id());
    }

    private static final int GHOST_H = 32;

    /** Place de tous les fantômes, en une passe : un élément « outil en main » va à sa vraie place (dernière boîte vue, sinon
     *  place par défaut Panels.ghost, réglages appliqués comme en jeu) si elle ne cache ni un panneau affiché ni un autre
     *  fantôme ; sinon, comme les panneaux à lignes absents, dans une pile sous le SUIT (colonnes à gauche). */
    private java.util.Map<String, Layout.Rect> ghostLayout() {
        java.util.Map<String, Layout.Rect> out = new java.util.LinkedHashMap<>();
        java.util.List<Layout.Rect> taken = new java.util.ArrayList<>();
        java.util.List<Panels.Def> all = Panels.all();
        for (Panels.Def o : all) {
            Layout.Rect shown = Layout.current(o.id());
            if (shown != null) taken.add(shown);
        }
        java.util.List<Panels.Def> stack = new java.util.ArrayList<>();
        for (Panels.Def o : all) {
            if (Layout.current(o.id()) != null) continue;
            HudConfig.PanelCfg c = this.cfg().peek(o.id());
            float s = HudWrap.scale(c);
            if (o.kind() == Panels.Kind.PANEL) {
                if (c.deplace) {
                    Layout.Rect g = new Layout.Rect(c.x, c.y, HudWrap.WIDTH * s, GHOST_H * s, -1);
                    out.put(o.id(), g);
                    taken.add(g);
                } else {
                    stack.add(o);
                }
            } else if (o.kind() == Panels.Kind.MOVABLE) {
                Layout.Rect g = this.preferredGhost(o);
                if (g != null && taken.stream().noneMatch(t -> overlap(g, t))) {
                    out.put(o.id(), g);
                    taken.add(g);
                } else {
                    stack.add(o);
                }
            }
        }
        Layout.Rect suit = Layout.current("suit");
        float top = suit != null && !this.cfg().peek("suit").deplace ? suit.bottom() + 6 : 6;
        float x = 6, y = top;
        for (Panels.Def o : stack) {
            HudConfig.PanelCfg c = this.cfg().peek(o.id());
            float s = HudWrap.scale(c);
            float h = GHOST_H * s, w = HudWrap.WIDTH * s;
            Layout.Rect slot = null;
            for (int guard = 0; guard < 200 && slot == null; guard++) {
                if (y + h > this.height - 20 && y > top) {
                    x += HudWrap.WIDTH + 6;
                    y = top;
                }
                Layout.Rect cand = new Layout.Rect(x, y, w, h, -1);
                Layout.Rect hit = null;
                for (Layout.Rect t : taken) if (overlap(cand, t)) { hit = t; break; }
                if (hit == null) slot = cand;
                else y = hit.bottom() + 4;
            }
            if (slot == null) slot = new Layout.Rect(x, y, w, h, -1);
            taken.add(slot);
            y = slot.bottom() + 4;
            if (o.kind() == Panels.Kind.MOVABLE && c.deplace) slot = new Layout.Rect(slot.x() + c.x, slot.y() + c.y, w, h, -1);
            out.put(o.id(), slot);
        }
        return out;
    }

    /** Vraie place d'un élément « outil en main » absent : dernière boîte vue, sinon place par défaut ; réglages appliqués. */
    private Layout.@Nullable Rect preferredGhost(Panels.Def d) {
        Layout.Rect base = Layout.base(d.id());
        float bx, by, bw, bh;
        if (base != null) {
            bx = base.x();
            by = base.y();
            bw = Math.max(base.w(), 60);
            bh = Math.max(base.h(), 20);
        } else {
            float[] gh = Panels.ghost(d.id(), this.width, this.height);
            if (gh == null) return null;
            bx = gh[0];
            by = gh[1];
            bw = gh[2];
            bh = gh[3];
        }
        HudConfig.PanelCfg c = this.cfg().peek(d.id());
        float s = HudWrap.scale(c);
        float dx = c.deplace ? c.x : 0, dy = c.deplace ? c.y : 0;
        return new Layout.Rect(bx + dx, by + dy, bw * s, bh * s, -1);
    }

    private static boolean overlap(Layout.Rect a, Layout.Rect b) {
        return a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
    }

    private void extractFrames(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (Panels.Def d : Panels.all()) {
            if (!d.movable()) continue;
            Layout.Rect r = this.rectOf(d);
            if (r == null) continue;
            HudConfig.PanelCfg c = this.cfg().peek(d.id());
            boolean ghost = r.frame() < 0;
            boolean sel = d.id().equals(this.selected);
            boolean hover = r.contains(mouseX, mouseY);
            int x0 = (int) Math.floor(r.x()), y0 = (int) Math.floor(r.y()), x1 = (int) Math.ceil(r.x() + r.w()), y1 = (int) Math.ceil(r.y() + r.h());
            if (ghost) {
                float s = HudWrap.scale(c);
                g.pose().pushMatrix();
                g.pose().translate(r.x(), r.y());
                g.pose().scale(s);
                int gw = Math.round(r.w() / s), gh = Math.round(r.h() / s);
                HudWrap.frame(g, this.font, 0, 0, gw, gh, Component.literal(this.font.plainSubstrByWidth(Panels.name(d), gw - 10)));
                if (gh >= 26) {
                    g.text(this.font, Component.translatable(K + "inactive"), 5, 17, LogicUi.TEXT_DIM, false);
                }
                g.pose().popMatrix();
            }
            if (c.masque) g.fill(x0, y0, x1, y1, 0x70E5583F);
            int color = sel ? LogicUi.AMBER : (hover ? 0xFFFFFFFF : 0xA0FFFFFF);
            g.outline(x0 - 1, y0 - 1, x1 - x0 + 2, y1 - y0 + 2, color);
            if (sel) g.outline(x0 - 2, y0 - 2, x1 - x0 + 4, y1 - y0 + 4, color);
            if (ghost || (d.kind() == Panels.Kind.PANEL && !sel && !hover && !c.masque)) continue;
            String label = Panels.name(d) + (c.masque ? " · " + Component.translatable(K + "hidden").getString() : "")
                + (Math.abs(HudWrap.scale(c) - 1F) > 0.01F ? String.format(" · x%.1f", HudWrap.scale(c)) : "");
            int ly = y0 - 11 < 0 ? y1 + 3 : y0 - 11;
            int lw = this.font.width(label);
            g.fill(x0 - 1, ly - 1, x0 + lw + 3, ly + 9, 0xC0000000);
            g.text(this.font, label, x0 + 1, ly, sel ? LogicUi.AMBER : LogicUi.TEXT, false);
        }
    }

    private void extractSide(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        this.hits.clear();
        int sx = this.sideX();
        LogicUi.panel(g, sx, PAD, SIDE_W, this.height - 2 * PAD);
        LogicUi.header(g, sx, PAD, SIDE_W);
        g.text(this.font, this.title, sx + 8, PAD + 5, LogicUi.AMBER, false);

        int top = this.listTop(), bottom = this.listBottom();
        int x = sx + 6, w = SIDE_W - 12;
        g.enableScissor(sx + 1, top, sx + SIDE_W - 1, bottom);
        int y = top - this.scroll;
        y = this.section(g, x, y, w, Component.translatable(K + "panels").getString());
        for (Panels.Def d : Panels.all()) {
            HudConfig.PanelCfg c = this.cfg().peek(d.id());
            boolean sel = d.id().equals(this.selected);
            String eye = Component.translatable(c.masque ? K + "show" : K + "hide").getString();
            int ew = this.font.width(eye);
            if (sel) g.fill(x - 2, y - 1, x + w + 2, y + ROW - 1, LogicUi.ROW_HOVER);
            g.text(this.font, LogicUi.trim(this.font, Panels.name(d), w - ew - 8), x, y + 1, c.masque ? LogicUi.TEXT_DIM : (sel ? LogicUi.AMBER : LogicUi.TEXT), false);
            g.text(this.font, eye, x + w - ew, y + 1, c.masque ? LogicUi.BAD : LogicUi.TEXT_DIM, false);
            String id = d.id();
            this.hit(x + w - ew - 2, y - 1, x + w + 2, y + ROW - 1, top, bottom, () -> c(id).masque = !c(id).masque);
            this.hit(x - 2, y - 1, x + w - ew - 2, y + ROW - 1, top, bottom, () -> this.select(id));
            y += ROW;
        }

        Panels.Def d = this.selectedDef();
        if (d != null) {
            HudConfig.PanelCfg c = this.cfg().peek(d.id());
            y += 4;
            y = this.section(g, x, y, w, Panels.name(d));
            if (d.movable()) {
                String sc = Component.translatable(K + "scale", String.format("%.1f", HudWrap.scale(c))).getString();
                g.text(this.font, sc, x, y + 1, LogicUi.TEXT, false);
                int bx = x + w - 2 * 14 - 4;
                this.smallButton(g, bx, y, "-", mouseX, mouseY, top, bottom, () -> this.rescale(d, -0.1F));
                this.smallButton(g, bx + 16, y, "+", mouseX, mouseY, top, bottom, () -> this.rescale(d, 0.1F));
                y += ROW + 2;
                String pos = Component.translatable(c.deplace ? K + "moved" : K + "origin").getString();
                g.text(this.font, pos, x, y + 1, LogicUi.TEXT_DIM, false);
                if (c.deplace || Math.abs(c.echelle - 1F) > 0.01F) {
                    String back = Component.translatable(K + "back_origin").getString();
                    int bw = this.font.width(back) + 6;
                    this.smallButton(g, x + w - bw, y, back, mouseX, mouseY, top, bottom, () -> {
                        HudConfig.PanelCfg pc = c(d.id());
                        pc.deplace = false;
                        pc.x = pc.y = 0;
                        pc.echelle = 1F;
                    });
                }
                y += ROW + 2;
            } else {
                g.text(this.font, Component.translatable(K + "hide_only"), x, y + 1, LogicUi.TEXT_DIM, false);
                y += ROW;
            }
            if (d.hasRows()) {
                y += 2;
                g.text(this.font, Component.translatable(K + "rows"), x, y + 1, LogicUi.AMBER_DIM, false);
                y += ROW;
                for (String row : d.rows()) {
                    boolean on = !c.lignesMasquees.contains(row);
                    y = this.check(g, x, y, w, Panels.rowName(d, row), on, mouseX, mouseY, top, bottom, () -> {
                        HudConfig.PanelCfg pc = c(d.id());
                        if (!pc.lignesMasquees.remove(row)) pc.lignesMasquees.add(row);
                    });
                }
            }
            if (d.takesInfos()) {
                y += 2;
                g.text(this.font, Component.translatable(K + "infos"), x, y + 1, LogicUi.AMBER_DIM, false);
                y += ROW;
                for (String info : InfoRows.ALL) {
                    boolean on = c.infos.contains(info);
                    y = this.check(g, x, y, w, InfoRows.label(info), on, mouseX, mouseY, top, bottom, () -> {
                        HudConfig.PanelCfg pc = c(d.id());
                        if (!pc.infos.remove(info)) pc.infos.add(info);
                    });
                }
            }
            if (d.kind() == Panels.Kind.CUSTOM) {
                y += 4;
                String del = Component.translatable(K + "delete_panel").getString();
                this.smallButton(g, x, y, del, mouseX, mouseY, top, bottom, () -> this.deletePanel(d.id()));
                y += ROW + 2;
            }
        }
        g.disableScissor();
        this.contentHeight = y + this.scroll - top;
        int max = Math.max(0, this.contentHeight - (bottom - top));
        if (this.scroll > max) this.scroll = max;
        if (max > 0) LogicUi.scrollbar(g, sx + SIDE_W - 5, top, bottom - top, this.scroll, bottom - top, this.contentHeight);
    }

    private HudConfig.PanelCfg c(String id) {
        return this.cfg().panel(id);
    }

    private int section(GuiGraphicsExtractor g, int x, int y, int w, String title) {
        g.text(this.font, title.toUpperCase(), x, y + 1, LogicUi.AMBER, false);
        g.fill(x, y + 10, x + w, y + 11, LogicUi.AMBER_DIM);
        return y + ROW + 3;
    }

    private int check(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean on, int mx, int my, int top, int bottom, Runnable action) {
        boolean hover = mx >= x - 2 && mx < x + w + 2 && my >= y - 1 && my < y + ROW - 1 && my >= top && my < bottom;
        if (hover) g.fill(x - 2, y - 1, x + w + 2, y + ROW - 1, LogicUi.ROW_ALT);
        g.outline(x, y, 8, 8, on ? LogicUi.AMBER : LogicUi.EDGE_LIGHT);
        if (on) g.fill(x + 2, y + 2, x + 6, y + 6, LogicUi.AMBER);
        g.text(this.font, LogicUi.trim(this.font, label, w - 14), x + 12, y, on ? LogicUi.TEXT : LogicUi.TEXT_DIM, false);
        this.hit(x - 2, y - 1, x + w + 2, y + ROW - 1, top, bottom, action);
        return y + ROW;
    }

    private void smallButton(GuiGraphicsExtractor g, int x, int y, String label, int mx, int my, int top, int bottom, Runnable action) {
        int w = Math.max(14, this.font.width(label) + 6);
        boolean hover = mx >= x && mx < x + w && my >= y - 1 && my < y + ROW && my >= top && my < bottom;
        g.fill(x, y - 1, x + w, y + ROW - 1, hover ? LogicUi.ROW_HOVER : LogicUi.PANEL_INSET);
        g.outline(x, y - 1, w, ROW, hover ? LogicUi.AMBER : LogicUi.EDGE_LIGHT);
        g.text(this.font, label, x + (w - this.font.width(label)) / 2, y + 1, hover ? LogicUi.AMBER : LogicUi.TEXT, false);
        this.hit(x, y - 1, x + w, y + ROW - 1, top, bottom, action);
    }

    private void hit(int x0, int y0, int x1, int y1, int top, int bottom, Runnable action) {
        int a = Math.max(y0, top), b = Math.min(y1, bottom);
        if (a < b) this.hits.add(new Hit(x0, a, x1, b, action));
    }

    private void rescale(Panels.Def d, float delta) {
        HudConfig.PanelCfg c = this.c(d.id());
        if (!c.deplace && d.kind() != Panels.Kind.MOVABLE) {
            Layout.Rect r = this.rectOf(d);
            if (r != null) {
                c.deplace = true;
                c.x = r.x();
                c.y = r.y();
            }
        }
        c.echelle = Math.round(Math.max(0.5F, Math.min(3F, HudWrap.scale(c) + delta)) * 10F) / 10F;
    }

    // ---------- souris / clavier ----------

    private boolean inSide(double mx, double my) {
        int sx = this.sideX();
        return mx >= sx && mx < sx + SIDE_W && my >= PAD && my < this.height - PAD;
    }

    private Panels.@Nullable Def panelAt(double mx, double my) {
        List<Panels.Def> all = Panels.all();
        Panels.Def sel = this.selectedDef();
        if (sel != null && sel.movable()) {
            Layout.Rect r = this.rectOf(sel);
            if (r != null && r.contains(mx, my)) return sel;
        }
        for (int i = all.size() - 1; i >= 0; i--) {
            Panels.Def d = all.get(i);
            if (!d.movable()) continue;
            Layout.Rect r = this.rectOf(d);
            if (r != null && r.contains(mx, my)) return d;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x(), my = event.y();
        if (this.inSide(mx, my)) {
            if (event.button() == 0) {
                for (Hit h : List.copyOf(this.hits)) {
                    if (h.in(mx, my)) {
                        h.action().run();
                        return true;
                    }
                }
            }
            return true;
        }
        Panels.Def d = this.panelAt(mx, my);
        if (d == null) return false;
        this.select(d.id());
        if (event.button() == 1) {
            HudConfig.PanelCfg c = this.c(d.id());
            c.masque = !c.masque;
            return true;
        }
        if (event.button() == 0) {
            HudConfig.PanelCfg c = this.c(d.id());
            Layout.Rect r = this.rectOf(d);
            if (d.kind() != Panels.Kind.MOVABLE && !c.deplace && r != null) {
                c.x = r.x();
                c.y = r.y();
            }
            this.dragId = d.id();
            this.dragStartX = mx;
            this.dragStartY = my;
            this.cfgStartX = c.x;
            this.cfgStartY = c.y;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.dragId != null) {
            HudConfig.PanelCfg c = this.c(this.dragId);
            float nx = Math.round(this.cfgStartX + (float) (event.x() - this.dragStartX));
            float ny = Math.round(this.cfgStartY + (float) (event.y() - this.dragStartY));
            if (c.deplace || nx != this.cfgStartX || ny != this.cfgStartY) {
                c.deplace = true;
                c.x = nx;
                c.y = ny;
            }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.dragId != null) {
            this.dragId = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.inSide(mx, my)) {
            this.scroll = Math.max(0, this.scroll - (int) Math.signum(sy) * ROW * 2);
            return true;
        }
        Panels.Def d = this.panelAt(mx, my);
        if (d != null) {
            this.select(d.id());
            this.rescale(d, sy > 0 ? 0.1F : -0.1F);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.rename != null && this.rename.isFocused() && event.key() != InputConstants.KEY_ESCAPE) {
            return super.keyPressed(event);
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            this.cancel();
            return true;
        }
        if (event.isConfirmation()) {
            this.save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
