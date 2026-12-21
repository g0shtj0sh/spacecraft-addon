package fr.scaddons.hud.mixin;

import fr.scaddons.hud.HudWrap;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Éditeur ouvert : les panneaux « outil en main » de SpaceCraft (construction, soudeuse, projection, boutons) se dessinent
 *  comme en jeu, pour être déplacés. Actif uniquement pendant leur dessin (HudWrap.pretendNoScreen). */
@Mixin(Gui.class)
public abstract class GuiScreenMixin {
    @Inject(method = "screen", at = @At("HEAD"), cancellable = true)
    private void sca$noScreen(CallbackInfoReturnable<Screen> cir) {
        if (HudWrap.pretendNoScreen) cir.setReturnValue(null);
    }
}
