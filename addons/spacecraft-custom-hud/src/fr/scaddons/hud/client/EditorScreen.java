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
    private double grabX, grabY;
    private boolean dragMoved;
    /** Le panneau saisi était déjà sélectionné : relâché sans bouger, il laisse la main au suivant de la superposition. */
    private boolean dragAgain;

    /** Place par défaut des panneaux non affichés et jamais déplacés : choisie une fois, puis figée (voir slot). */
    private final java.util.Map<String, float[]> slots = new java.util.HashMap<>();
    private int slotsW, slotsH;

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
        this.dragId = null;
        if (this.slotsW != this.width || this.slotsH != this.height) {
            this.slots.clear();
            this.slotsW = this.width;
            this.slotsH = this.height;
        }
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
        this.slots.clear();
        this.dragId = null;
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
        List<String> lines = this.hintLines();
        int hx = this.sideLeft ? SIDE_W + 2 * PAD : PAD, hw = 0;
        for (String line : lines) hw = Math.max(hw, this.font.width(line));
        int hy = this.height - 2 - HINT_ROW * lines.size();
        g.fill(hx - 3, hy - 3, hx + hw + 3, this.height - 2, 0xC0000000);
        for (String line : lines) {
            g.text(this.font, line, hx, hy, LogicUi.TEXT, true);
            hy += HINT_ROW;
        }
    }

    private static final int HINT_ROW = 10;
    private static final String HINT_SEP = " · ";

    /** Aide du bas en entier, sur autant de lignes qu'il faut à côté du volet : coupée entre deux gestes,
     *  ou entre deux mots si un geste seul est plus large que la place. */
    private List<String> hintLines() {
        int maxW = this.width - SIDE_W - 3 * PAD;
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String item : Component.translatable(K + "hint").getString().split(HINT_SEP)) {
            String sep = line.isEmpty() ? "" : HINT_SEP;
            if (this.font.width(line + sep + item) <= maxW) {
                line += sep + item;
                continue;
            }
            if (!line.isEmpty()) lines.add(line);
            line = "";
            for (String word : item.split(" ")) {
                String longer = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && this.font.width(longer) > maxW) {
                    lines.add(line);
                    line = word;
                } else line = longer;
            }
        }
        lines.add(line);
        return lines;
    }

    /** Hauteur laissée libre en bas par le rangement des fantômes : 20 pour une ligne d'aide. */
    private int hintHeight() {
        return 10 + HINT_ROW * this.hintLines().size();
    }

    /** Rectangle d'un panneau à l'écran : celui dessiné à l'instant, sinon celui du fantôme. */
    private Layout.@Nullable Rect rectOf(Panels.Def d) {
        Layout.Rect r = Layout.current(d.id());
        if (r == null) return this.ghostRect(d);
        // s'il disparaît (alerte finie, clignotement), son fantôme reste là où il était
        if (!this.cfg().peek(d.id()).deplace) {
            Layout.Rect home = this.home(d, r);
            if (home != null) this.slots.put(d.id(), new float[] {home.x(), home.y()});
        }
        return r;
    }

    private static final int GHOST_H = 32;

    /** Fantôme d'un panneau pas affiché. Posé par le joueur : exactement là, même sur un autre. Sinon : sa place par défaut. */
    private Layout.@Nullable Rect ghostRect(Panels.Def d) {
        float[] size = this.ghostSize(d);
        if (size == null) return null;
        HudConfig.PanelCfg c = this.cfg().peek(d.id());
        float s = HudWrap.scale(c);
        float bx = 6, by = 6;
        if (!c.deplace) {
            float[] slot = this.slot(d);
            bx = slot[0];
            by = slot[1];
        } else if (d.kind() == Panels.Kind.MOVABLE) {
            float[] real = this.realPlace(d);
            bx = real[0];
            by = real[1];
        }
        return HudWrap.place(d, c, bx, by, size[0] * s, size[1] * s, this.width, this.height);
    }

    /** Taille d'un fantôme à l'échelle 1, ou null (un panneau « INFOS » est toujours dessiné, il n'a pas de fantôme). */
    private float @Nullable [] ghostSize(Panels.Def d) {
        if (d.kind() == Panels.Kind.PANEL) {
            Layout.Rect r = Layout.last(d.id());
            float w = HudWrap.WIDTH * HudWrap.hudRatio();
            return new float[] {w, r == null ? GHOST_H * HudWrap.hudRatio() : r.h() * w / r.w()};
        }
        if (d.kind() != Panels.Kind.MOVABLE) return null;
        Layout.Rect base = Layout.base(d.id());
        if (base != null) return Layout.recent(d.id()) ? new float[] {base.w(), base.h()} : new float[] {Math.max(base.w(), 60), Math.max(base.h(), 20)};
        float[] g = Panels.ghost(d.id(), this.width, this.height);
        return new float[] {g[2], g[3]};
    }

    /** Place d'origine d'un élément « outil en main » : dernière boîte vue, sinon place par défaut. */
    private float[] realPlace(Panels.Def d) {
        Layout.Rect base = Layout.base(d.id());
        return base != null ? new float[] {base.x(), base.y()} : Panels.ghost(d.id(), this.width, this.height);
    }

    /** Place par défaut d'un fantôme jamais déplacé. L'anti-chevauchement ne sert qu'ici, et une seule fois : les places sont
     *  ensuite figées, déplacer un panneau n'en fait bouger aucun autre. */
    private float[] slot(Panels.Def d) {
        if (!this.slots.containsKey(d.id())) this.assignSlots();
        return this.slots.get(d.id());
    }

    private void assignSlots() {
        List<Layout.Rect> taken = new ArrayList<>();
        List<Panels.Def> missing = new ArrayList<>();
        for (Panels.Def o : Panels.all()) {
            float[] size = this.ghostSize(o), at = this.slots.get(o.id());
            Layout.Rect shown = Layout.last(o.id());
            if (shown != null) {
                Layout.Rect home = this.home(o, shown);
                if (home == null) continue;
                taken.add(home);
                if (size != null) this.slots.put(o.id(), new float[] {home.x(), home.y()});
            } else if (at != null && size != null) taken.add(new Layout.Rect(at[0], at[1], size[0], size[1], -1));
            else if (size != null) missing.add(o);
        }
        List<Panels.Def> stack = new ArrayList<>();
        for (Panels.Def o : missing) {
            float[] size = this.ghostSize(o);
            float[] at = o.kind() == Panels.Kind.MOVABLE ? this.realPlace(o) : null;
            Layout.Rect g = at == null ? null : new Layout.Rect(at[0], at[1], size[0], size[1], -1);
            if (g != null && taken.stream().noneMatch(t -> overlap(g, t))) {
                this.slots.put(o.id(), new float[] {g.x(), g.y()});
                taken.add(g);
            } else {
                stack.add(o);
            }
        }
        // les autres : pile sous le SUIT, en colonnes à gauche
        Layout.Rect suit = Layout.last("suit");
        float top = suit != null ? this.home(Panels.SUIT, suit).bottom() + 6 : 6;
        float x = 6, y = top;
        int limit = this.height - this.hintHeight();
        for (Panels.Def o : stack) {
            float[] size = this.ghostSize(o);
            Layout.Rect slot = null;
            for (int guard = 0; guard < 200 && slot == null; guard++) {
                if (y + size[1] > limit && y > top) {
                    x += HudWrap.WIDTH * HudWrap.hudRatio() + 6;
                    y = top;
                }
                Layout.Rect cand = new Layout.Rect(x, y, size[0], size[1], -1);
                Layout.Rect hit = null;
                for (Layout.Rect t : taken) if (overlap(cand, t)) { hit = t; break; }
                if (hit == null) slot = cand;
                else y = hit.bottom() + 4;
            }
            if (slot == null) slot = new Layout.Rect(x, y, size[0], size[1], -1);
            boolean fits = slot.x() + size[0] <= this.width && slot.bottom() <= this.height;
            if (!fits) {
                // colonnes pleines (HUD agrandi, petite fenêtre) : ailleurs à l'écran
                slot = this.leastCovered(taken, size);
            }
            taken.add(slot);
            if (fits) y = slot.bottom() + 4;
            this.slots.put(o.id(), new float[] {slot.x(), slot.y()});
        }
    }

    /** Place dans l'écran qui recouvre le moins les autres panneaux : libre s'il en reste une. */
    private Layout.Rect leastCovered(List<Layout.Rect> taken, float[] size) {
        Layout.Rect best = null;
        float min = Float.MAX_VALUE;
        float maxX = Math.max(0, this.width - size[0]), maxY = Math.max(0, this.height - this.hintHeight() - size[1]);
        for (float x = Math.min(6, maxX); x <= maxX; x += 4) {
            for (float y = Math.min(6, maxY); y <= maxY; y += 4) {
                Layout.Rect cand = new Layout.Rect(x, y, size[0], size[1], -1);
                float covered = 0;
                for (Layout.Rect t : taken) {
                    if (overlap(cand, t)) {
                        covered += (Math.min(cand.right(), t.right()) - Math.max(cand.x(), t.x())) * (Math.min(cand.bottom(), t.bottom()) - Math.max(cand.y(), t.y()));
                    }
                }
                if (covered == 0) return cand;
                if (covered < min) {
                    min = covered;
                    best = cand;
                }
            }
        }
        return best;
    }

    /** Place d'origine d'un panneau affiché, où que le joueur l'ait mis : les places par défaut n'en dépendent jamais. */
    private Layout.@Nullable Rect home(Panels.Def d, Layout.Rect shown) {
        if (d.kind() == Panels.Kind.MOVABLE) return Layout.base(d.id());
        if (d.kind() == Panels.Kind.CUSTOM) return this.cfg().peek(d.id()).deplace ? null : shown;
        float k = HudWrap.hudRatio(), w = HudWrap.WIDTH * k;
        float h = shown.h() * w / shown.w();
        Layout.Rect suit = d == Panels.SUIT ? null : Layout.last("suit");
        float y = suit == null ? 6 * k : 6 * k + suit.h() * w / suit.w() + 4 * k;
        return new Layout.Rect(6 * k, y, w, h, -1);
    }

    /** Panneau dessiné au-dessus des autres : celui qui est saisi, sinon le sélectionné. */
    public boolean isRaised(String id) {
        return id.equals(this.dragId != null ? this.dragId : this.selected);
    }

    private static boolean overlap(Layout.Rect a, Layout.Rect b) {
        return a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
    }

    private void extractFrames(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Panels.Def raised = null;
        List<Panels.Def> under = this.inSide(mouseX, mouseY) ? List.of() : this.panelsAt(mouseX, mouseY);
        Panels.Def target = this.dragId != null ? Panels.byId(this.dragId) : this.pick(under);
        for (Panels.Def d : Panels.all()) {
            if (!d.movable()) continue;
            if (this.isRaised(d.id())) raised = d;
            else this.extractFrame(g, d, d.equals(target), "");
        }
        HudWrap.drawOnTop(g);
        if (raised == null) return;
        String more = "";
        if (this.dragId == null && under.size() > 1 && raised.equals(target)) {
            more = " · " + (under.indexOf(raised) + 1) + "/" + under.size() + " " + Component.translatable(K + "next").getString();
        }
        this.extractFrame(g, raised, raised.equals(target), more);
    }

    private void extractFrame(GuiGraphicsExtractor g, Panels.Def d, boolean hover, String more) {
        Layout.Rect r = this.rectOf(d);
        if (r == null) return;
        HudConfig.PanelCfg c = this.cfg().peek(d.id());
        boolean ghost = this.isGhost(d);
        boolean sel = d.id().equals(this.selected);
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
        if (more.isEmpty() && (ghost || (d.kind() == Panels.Kind.PANEL && !sel && !hover && !c.masque))) return;
        String label = Panels.name(d) + (c.masque ? " · " + Component.translatable(K + "hidden").getString() : "")
            + (Math.abs(HudWrap.scale(c) - 1F) > 0.01F ? String.format(" · x%.1f", HudWrap.scale(c)) : "") + more;
        int ly = y0 - 11 < 0 ? y1 + 3 : y0 - 11;
        int lw = this.font.width(label);
        int lx = Math.max(1, Math.min(x0, this.width - lw - 4));
        g.fill(lx - 1, ly - 1, lx + lw + 3, ly + 9, 0xC0000000);
        g.text(this.font, label, lx + 1, ly, sel ? LogicUi.AMBER : LogicUi.TEXT, false);
    }

    private boolean isGhost(Panels.Def d) {
        return Layout.current(d.id()) == null && !Layout.recent(d.id());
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
                        pc.absolu = false;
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
            if (r != null) HudWrap.moveTo(d, c, r.x(), r.y(), r.w(), r.h(), this.width, this.height);
        }
        c.echelle = Math.round(Math.max(0.5F, Math.min(3F, HudWrap.scale(c) + delta)) * 10F) / 10F;
    }

    // ---------- souris / clavier ----------

    private boolean inSide(double mx, double my) {
        int sx = this.sideX();
        return mx >= sx && mx < sx + SIDE_W && my >= PAD && my < this.height - PAD;
    }

    /** Tous les panneaux sous ce point, du dessus vers le dessous (ordre du jeu, fantômes par-dessus), sélection ignorée. */
    private List<Panels.Def> panelsAt(double mx, double my) {
        List<Panels.Def> shown = new ArrayList<>(), ghosts = new ArrayList<>();
        for (Panels.Def d : Panels.all()) {
            if (!d.movable()) continue;
            Layout.Rect r = this.rectOf(d);
            if (r != null && r.contains(mx, my)) (this.isGhost(d) ? ghosts : shown).add(d);
        }
        shown.sort(java.util.Comparator.comparingInt(d -> Layout.order(d.id())));
        shown.addAll(ghosts);
        java.util.Collections.reverse(shown);
        return shown;
    }

    /** Panneau visé dans une superposition : celui déjà sélectionné s'il en fait partie, sinon celui du dessus. */
    private Panels.@Nullable Def pick(List<Panels.Def> under) {
        for (Panels.Def d : under) if (d.id().equals(this.selected)) return d;
        return under.isEmpty() ? null : under.get(0);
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
        if (this.dragId != null) return true; // un panneau est saisi : la cible ne change pas avant le relâchement
        Panels.Def d = this.pick(this.panelsAt(mx, my));
        if (d == null) return false;
        boolean again = d.id().equals(this.selected);
        this.select(d.id());
        if (event.button() == 1) {
            HudConfig.PanelCfg c = this.c(d.id());
            c.masque = !c.masque;
            return true;
        }
        if (event.button() == 0) {
            Layout.Rect r = this.rectOf(d);
            this.dragId = d.id();
            this.dragMoved = false;
            this.dragAgain = again;
            this.grabX = mx - r.x();
            this.grabY = my - r.y();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.dragId == null) return super.mouseDragged(event, dx, dy);
        Panels.Def d = Panels.byId(this.dragId);
        Layout.Rect r = d == null ? null : this.rectOf(d);
        if (r == null) return true;
        float left = Math.round(event.x() - this.grabX), top = Math.round(event.y() - this.grabY);
        if (!this.dragMoved && Math.abs(left - r.x()) < 1 && Math.abs(top - r.y()) < 1) return true;
        this.dragMoved = true;
        HudWrap.moveTo(d, this.c(d.id()), left, top, r.w(), r.h(), this.width, this.height);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.dragId == null) return super.mouseReleased(event);
        if (event.button() != 0) return true;
        String id = this.dragId;
        this.dragId = null;
        if (!this.dragMoved && this.dragAgain) {
            // clic répété sans bouger : panneau suivant de la superposition
            List<Panels.Def> under = this.panelsAt(event.x(), event.y());
            for (int i = 0; i < under.size(); i++) {
                if (under.get(i).id().equals(id)) {
                    this.select(under.get((i + 1) % under.size()).id());
                    break;
                }
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.dragId == null && this.inSide(mx, my)) {
            this.scroll = Math.max(0, this.scroll - (int) Math.signum(sy) * ROW * 2);
            return true;
        }
        Panels.Def d = this.dragId != null ? Panels.byId(this.dragId) : this.pick(this.panelsAt(mx, my));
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
