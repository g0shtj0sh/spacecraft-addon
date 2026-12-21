package fr.scaddons.hud.mixin;

import com.spacecraft.client.hud.HudPalette;
import fr.scaddons.hud.Recorder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pendant l'enregistrement d'un panneau, le cadre de SpaceCraft est noté (origine, titre) puis redessiné par l'addon. */
@Mixin(HudPalette.class)
public abstract class HudPaletteMixin {
    @Inject(method = "panel", at = @At("HEAD"), cancellable = true)
    private static void sca$panel(GuiGraphicsExtractor g, Font font, int x0, int y0, int height, Component title, CallbackInfo ci) {
        if (Recorder.panel(g, x0, y0, height, title)) ci.cancel();
    }
}
