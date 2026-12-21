package fr.scaddons.hud.mixin;

import com.spacecraft.client.tabs.InventoryTabBar;
import fr.scaddons.hud.ThemeCtx;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Onglets SpaceCraft posés sur l'inventaire de Minecraft (écran non SpaceCraft) : thème appliqué à leurs couleurs. */
@Mixin(InventoryTabBar.class)
public abstract class TabBarMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void sca$themeOn(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ThemeCtx.push();
    }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void sca$themeOff(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ThemeCtx.pop();
    }
}
