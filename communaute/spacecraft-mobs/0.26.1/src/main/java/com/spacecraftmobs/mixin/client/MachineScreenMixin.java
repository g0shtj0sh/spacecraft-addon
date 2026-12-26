package com.spacecraftmobs.mixin.client;

import com.spacecraft.client.screen.MachineScreen;
import com.spacecraft.content.menu.MachineLayout;
import com.spacecraft.content.menu.MachineMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Barre de defilement a cote des recettes : la liste defilait deja a la molette, mais rien ne le montrait. */
@Mixin(MachineScreen.class)
public abstract class MachineScreenMixin extends AbstractContainerScreen<MachineMenu> {
    @Unique private static final int BAR_X = 173, BAR_Y = 16, BAR_W = 11, ARROW = 10;
    @Unique private static final int AMBER = 0xFFFFB000, AMBER_DIM = 0xFF7A5A12, TRACK = 0xFF15181B, EDGE = 0xFF59616B, OFF = 0xFF3A4048;

    @Shadow @Final private MachineLayout layout;
    @Shadow private int scrollRow;
    @Unique private boolean spacecraftMobs$dragging;

    private MachineScreenMixin(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Shadow private List<?> recipes() { throw new AssertionError(); }

    @Unique private int spacecraftMobs$height() { return layout.recipeRows() * 18; }

    /** Nombre de lignes cachees ; 0 quand tout tient a l'ecran. */
    @Unique private int spacecraftMobs$max() {
        return layout == MachineLayout.ASSEMBLER ? Math.max(0, Mth.positiveCeilDiv(recipes().size(), 9) - layout.recipeRows()) : 0;
    }

    @Unique private int spacecraftMobs$track() { return spacecraftMobs$height() - 2 * ARROW; }

    @Unique private int spacecraftMobs$thumb(int max) {
        return Math.max(8, spacecraftMobs$track() * layout.recipeRows() / (layout.recipeRows() + max));
    }

    @Unique private void spacecraftMobs$scrollTo(int row) { scrollRow = Mth.clamp(row, 0, spacecraftMobs$max()); }

    @Unique private boolean spacecraftMobs$over(double x, double y) {
        return x >= leftPos + BAR_X && x < leftPos + BAR_X + BAR_W && y >= topPos + BAR_Y && y < topPos + BAR_Y + spacecraftMobs$height();
    }

    @Unique private void spacecraftMobs$dragTo(double y) {
        int max = spacecraftMobs$max(), thumb = spacecraftMobs$thumb(max);
        double room = Math.max(1, spacecraftMobs$track() - thumb);
        spacecraftMobs$scrollTo((int) Math.round((y - topPos - BAR_Y - ARROW - thumb / 2.0) / room * max));
    }

    @Inject(method = "extractPanelContents", at = @At("TAIL"))
    private void spacecraftMobs$drawBar(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo info) {
        int max = spacecraftMobs$max();
        if (max == 0) return;
        int x = leftPos + BAR_X, y = topPos + BAR_Y, h = spacecraftMobs$height();
        graphics.fill(x, y, x + BAR_W, y + h, EDGE);
        graphics.fill(x + 1, y + 1, x + BAR_W - 1, y + h - 1, TRACK);
        boolean over = spacecraftMobs$over(mouseX, mouseY);
        // La fleche du bas clignote tant qu'il reste des objets en dessous.
        boolean blink = System.currentTimeMillis() / 500 % 2 == 0;
        spacecraftMobs$arrow(graphics, x, y, true, scrollRow > 0, scrollRow > 0 && over && mouseY < y + ARROW);
        spacecraftMobs$arrow(graphics, x, y + h - ARROW, false, scrollRow < max, scrollRow < max && (blink || over && mouseY >= y + h - ARROW));
        int thumb = spacecraftMobs$thumb(max), top = y + ARROW + (spacecraftMobs$track() - thumb) * scrollRow / max;
        graphics.fill(x + 2, top, x + BAR_W - 2, top + thumb, AMBER_DIM);
        graphics.fill(x + 2, top, x + BAR_W - 3, top + thumb - 1, spacecraftMobs$dragging ? 0xFFFFD060 : AMBER);
    }

    @Unique private static void spacecraftMobs$arrow(GuiGraphicsExtractor graphics, int x, int y, boolean up, boolean usable, boolean bright) {
        if (bright) graphics.fill(x + 1, y + 1, x + BAR_W - 1, y + ARROW - 1, AMBER);
        int color = bright ? TRACK : usable ? AMBER : OFF;
        for (int i = 0; i < 4; i++) {
            int line = y + (up ? 3 + i : 6 - i);
            graphics.fill(x + 5 - i, line, x + 6 + i, line + 1, color);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void spacecraftMobs$clickBar(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> info) {
        if (event.button() != 0 || spacecraftMobs$max() == 0 || !spacecraftMobs$over(event.x(), event.y())) return;
        double y = event.y() - topPos - BAR_Y;
        if (y < ARROW) spacecraftMobs$scrollTo(scrollRow - 1);
        else if (y >= spacecraftMobs$height() - ARROW) spacecraftMobs$scrollTo(scrollRow + 1);
        else {
            spacecraftMobs$dragging = true;
            spacecraftMobs$dragTo(event.y());
        }
        info.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void spacecraftMobs$wheelOnBar(double x, double y, double dx, double dy, CallbackInfoReturnable<Boolean> info) {
        if (spacecraftMobs$max() == 0 || !spacecraftMobs$over(x, y)) return;
        spacecraftMobs$scrollTo(scrollRow - (int) Math.signum(dy));
        info.setReturnValue(true);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!spacecraftMobs$dragging) return super.mouseDragged(event, dx, dy);
        spacecraftMobs$dragTo(event.y());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!spacecraftMobs$dragging) return super.mouseReleased(event);
        spacecraftMobs$dragging = false;
        return true;
    }
}
