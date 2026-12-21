package fr.scaddons.hud.client;

import com.spacecraft.client.logic.LogicButton;
import com.spacecraft.client.logic.LogicUi;
import fr.scaddons.hud.HudConfig;
import fr.scaddons.hud.HudWrap;
import fr.scaddons.hud.Theme;
import fr.scaddons.hud.ThemeCtx;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Thème : couleur d'accent + couleur et opacité du fond, appliqués en direct à tout SpaceCraft (HUD, écrans des blocs) et à
 * nos addons. Nuancier + code hex. Ouvert depuis le mode édition (OK revient à l'éditeur) ou par /hud theme (Enregistrer).
 */
public final class ThemeScreen extends Screen {
    private static final String K = "sc_custom_hud.theme.";
    private static final int W = 340;
    private static final int H = 214;
    private static final int PAD = 8;
    private static final int SW = 14;
    private static final int BTN_H = 12;

    private static final int[] ACCENTS = {0xFFB000, 0x3FA9F5, 0x2FD4C8, 0x6FD14A, 0xE5484D, 0xA070FF, 0xFF6FB5, 0xFFE14A, 0xE8EDF2, 0xFF7A20};
    private static final int[] BACKS = {0x2B3036, 0x141414, 0x14213A, 0x16261C, 0x2E1518, 0x3A3A3A, 0x241A36, 0x0E2A2E};

    private final @Nullable Screen parent;
    private final String oldAccent, oldFond;
    private final int oldAlpha;
    private boolean closing;
    private @Nullable EditBox accentBox, fondBox;
    private int left, top;
    private boolean draggingAlpha;

    public ThemeScreen(@Nullable Screen parent) {
        super(Component.translatable(K + "title"));
        this.parent = parent;
        HudConfig c = HudConfig.get();
        this.oldAccent = c.accent;
        this.oldFond = c.fond;
        this.oldAlpha = c.opacite;
    }

    private HudConfig cfg() {
        return HudConfig.get();
    }

    private int sliderX() { return this.left + PAD; }
    private int sliderY() { return this.top + 150; }
    private int sliderW() { return 150; }

    @Override
    protected void init() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
        int x = this.left + PAD;
        this.accentBox = this.hexBox(x + 18, this.top + 58, this.cfg().accent, v -> {
            this.cfg().accent = Theme.hex(v);
            this.cfg().applyTheme();
        });
        this.fondBox = this.hexBox(x + 18, this.top + 120, this.cfg().fond, v -> {
            this.cfg().fond = Theme.hex(v);
            this.cfg().applyTheme();
        });
        int inner = W - 2 * PAD, gap = 6, third = (inner - 2 * gap) / 3;
        int by = this.top + H - PAD - BTN_H;
        this.addRenderableWidget(LogicButton.button(x, by, third, BTN_H, Component.translatable(K + "reset"), b -> {
            this.cfg().accent = Theme.hex(Theme.DEF_ACCENT);
            this.cfg().fond = Theme.hex(Theme.DEF_BG);
            this.cfg().opacite = Theme.DEF_ALPHA;
            this.cfg().applyTheme();
            this.syncBoxes();
        }));
        this.addRenderableWidget(LogicButton.button(x + third + gap, by, third, BTN_H, Component.translatable(K + "cancel"), b -> this.cancel()));
        this.addRenderableWidget(LogicButton.button(x + 2 * (third + gap), by, inner - 2 * (third + gap), BTN_H,
            Component.translatable(this.parent != null ? K + "ok" : K + "save"), b -> this.confirm()));
    }

    private EditBox hexBox(int x, int y, String value, java.util.function.IntConsumer onValid) {
        EditBox box = new EditBox(this.font, x, y, 60, BTN_H, Component.literal("hex"));
        box.setMaxLength(7);
        box.setValue("#" + value);
        box.setResponder(t -> {
            int v = Theme.parse(t);
            box.setTextColor(v < 0 ? LogicUi.BAD : LogicUi.TEXT);
            if (v >= 0) onValid.accept(v);
        });
        this.addRenderableWidget(box);
        return box;
    }

    private void syncBoxes() {
        if (this.accentBox != null) this.accentBox.setValue("#" + this.cfg().accent);
        if (this.fondBox != null) this.fondBox.setValue("#" + this.cfg().fond);
    }

    private void cancel() {
        this.closing = true;
        this.cfg().accent = this.oldAccent;
        this.cfg().fond = this.oldFond;
        this.cfg().opacite = this.oldAlpha;
        this.cfg().applyTheme();
        this.minecraft.gui.setScreen(this.parent);
    }

    private void confirm() {
        this.closing = true;
        if (this.parent == null) HudConfig.save();
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public void onClose() {
        this.cancel();
    }

    @Override
    public void removed() {
        if (!this.closing) {
            this.cfg().accent = this.oldAccent;
            this.cfg().fond = this.oldFond;
            this.cfg().opacite = this.oldAlpha;
            this.cfg().applyTheme();
        }
    }

    // ---------- dessin ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x60000000);
        LogicUi.panel(g, this.left, this.top, W, H);
        LogicUi.header(g, this.left, this.top, W);
        g.text(this.font, this.title, this.left + PAD, this.top + 5, LogicUi.AMBER, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        int x = this.left + PAD;
        // accent
        g.text(this.font, Component.translatable(K + "accent"), x, this.top + 22, LogicUi.AMBER, false);
        this.swatches(g, x, this.top + 36, ACCENTS, Theme.parse(this.cfg().accent), mouseX, mouseY);
        this.chip(g, x, this.top + 58, Theme.parse(this.cfg().accent));
        // fond
        g.text(this.font, Component.translatable(K + "background"), x, this.top + 84, LogicUi.AMBER, false);
        this.swatches(g, x, this.top + 98, BACKS, Theme.parse(this.cfg().fond), mouseX, mouseY);
        this.chip(g, x, this.top + 120, Theme.parse(this.cfg().fond));
        // opacité
        int a = this.cfg().opacite;
        g.text(this.font, Component.translatable(K + "opacity", Math.round(a * 100F / 255F)), x, this.sliderY() - 12, LogicUi.TEXT, false);
        int sx = this.sliderX(), sy = this.sliderY(), sw = this.sliderW();
        LogicUi.well(g, sx, sy, sw, 6);
        g.fill(sx, sy, sx + Math.round(sw * a / 255F), sy + 6, LogicUi.AMBER_DIM);
        int knob = sx + Math.round(sw * a / 255F);
        g.fill(knob - 2, sy - 2, knob + 2, sy + 8, LogicUi.AMBER);
        g.text(this.font, Component.translatable(K + "live"), x, this.top + 166, LogicUi.TEXT_DIM, false);

        // aperçu : un panneau HUD + des éléments d'écran
        int px = this.left + W - PAD - HudWrap.WIDTH, py = this.top + 22;
        ThemeCtx.push();
        try {
            HudWrap.frame(g, this.font, px, py, HudWrap.WIDTH, 62, Component.translatable(K + "preview"));
            g.text(this.font, Component.translatable("hud.spacecraft.suit.energy"), px + 5, py + 17, HudWrap.LABEL, false);
            g.fill(px + 50, py + 19, px + 88, py + 24, 0xFF15181B);
            g.fill(px + 50, py + 19, px + 80, py + 24, HudWrap.AMBER);
            g.text(this.font, "82%", px + 145 - this.font.width("82%"), py + 17, HudWrap.AMBER, false);
            g.text(this.font, Component.translatable("hud.spacecraft.suit.helmet"), px + 5, py + 27, HudWrap.LABEL, false);
            String closed = Component.translatable("hud.spacecraft.suit.closed").getString();
            g.text(this.font, closed, px + 145 - this.font.width(closed), py + 27, HudWrap.AMBER, false);
            g.text(this.font, Component.translatable("hud.spacecraft.suit.environment"), px + 5, py + 37, HudWrap.LABEL, false);
            String vac = Component.translatable("hud.spacecraft.suit.vacuum").getString();
            g.text(this.font, vac, px + 145 - this.font.width(vac), py + 37, 0xFFE5583F, false);
            g.text(this.font, Component.translatable("hud.spacecraft.suit.gravity"), px + 5, py + 47, HudWrap.LABEL, false);
            g.text(this.font, "1.00 g", px + 145 - this.font.width("1.00 g"), py + 47, HudWrap.AMBER, false);
            int by = py + 72;
            LogicUi.button(g, this.font, px, by, 72, 14, Component.translatable(K + "sample_button"), false, true, true);
            LogicUi.button(g, this.font, px + 78, by, 72, 14, Component.translatable(K + "sample_button2"), true, false, true);
            LogicUi.well(g, px, by + 22, HudWrap.WIDTH, 30);
            g.text(this.font, Component.translatable(K + "sample_text"), px + 4, by + 26, LogicUi.TEXT, false);
            g.fill(px + 4, by + 38, px + HudWrap.WIDTH - 4, by + 42, 0xFF15181B);
            g.fill(px + 4, by + 38, px + 100, by + 42, LogicUi.AMBER);
        } finally {
            ThemeCtx.pop();
        }
    }

    private void swatches(GuiGraphicsExtractor g, int x, int y, int[] colors, int current, int mx, int my) {
        ThemeCtx.bypass(true);
        try {
            for (int i = 0; i < colors.length; i++) {
                int sx = x + i * (SW + 3);
                boolean sel = colors[i] == current;
                boolean hover = mx >= sx && mx < sx + SW && my >= y && my < y + SW;
                g.fill(sx - 1, y - 1, sx + SW + 1, y + SW + 1, sel ? 0xFFFFFFFF : (hover ? 0xFFB0B0B0 : 0xFF000000));
                g.fill(sx, y, sx + SW, y + SW, 0xFF000000 | colors[i]);
            }
        } finally {
            ThemeCtx.bypass(false);
        }
    }

    private void chip(GuiGraphicsExtractor g, int x, int y, int color) {
        ThemeCtx.bypass(true);
        try {
            g.fill(x - 1, y - 1, x + 13, y + BTN_H + 1, 0xFF000000);
            g.fill(x, y, x + 12, y + BTN_H, 0xFF000000 | Math.max(0, color));
        } finally {
            ThemeCtx.bypass(false);
        }
    }

    private int swatchAt(double mx, double my, int x, int y, int count) {
        if (my < y || my >= y + SW) return -1;
        for (int i = 0; i < count; i++) {
            int sx = x + i * (SW + 3);
            if (mx >= sx && mx < sx + SW) return i;
        }
        return -1;
    }

    // ---------- souris / clavier ----------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() != 0) return false;
        int x = this.left + PAD;
        int i = this.swatchAt(event.x(), event.y(), x, this.top + 36, ACCENTS.length);
        if (i >= 0) {
            this.cfg().accent = Theme.hex(ACCENTS[i]);
            this.cfg().applyTheme();
            this.syncBoxes();
            return true;
        }
        i = this.swatchAt(event.x(), event.y(), x, this.top + 98, BACKS.length);
        if (i >= 0) {
            this.cfg().fond = Theme.hex(BACKS[i]);
            this.cfg().applyTheme();
            this.syncBoxes();
            return true;
        }
        if (event.x() >= this.sliderX() - 3 && event.x() <= this.sliderX() + this.sliderW() + 3 && event.y() >= this.sliderY() - 4
            && event.y() <= this.sliderY() + 10) {
            this.draggingAlpha = true;
            this.setAlpha(event.x());
            return true;
        }
        return false;
    }

    private void setAlpha(double mx) {
        float f = (float) ((mx - this.sliderX()) / this.sliderW());
        this.cfg().opacite = Math.max(0, Math.min(255, Math.round(f * 255F)));
        this.cfg().applyTheme();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.draggingAlpha) {
            this.setAlpha(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.draggingAlpha = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            this.cancel();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
