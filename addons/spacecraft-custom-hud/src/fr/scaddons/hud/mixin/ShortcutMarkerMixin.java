package fr.scaddons.hud.mixin;

import com.spacecraft.client.construction.ShortcutMarker;
import fr.scaddons.hud.ThemeCtx;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coin ambre des raccourcis de construction (sur les objets, partout) : suit le thème. */
@Mixin(ShortcutMarker.class)
public abstract class ShortcutMarkerMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private static void sca$themeOn(GuiGraphicsExtractor g, ItemStack stack, int x, int y, CallbackInfo ci) {
        ThemeCtx.push();
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private static void sca$themeOff(GuiGraphicsExtractor g, ItemStack stack, int x, int y, CallbackInfo ci) {
        ThemeCtx.pop();
    }
}
