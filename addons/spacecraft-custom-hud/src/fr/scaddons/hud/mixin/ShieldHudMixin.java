package fr.scaddons.hud.mixin;

import com.spacecraft.client.shield.ShieldHud;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.hud.Recorder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Panneau du bouclier (0.4.0), dessiné par SpaceCraft au milieu du panneau VAISSEAU : ses ordres sont rangés à part. */
@Mixin(ShieldHud.class)
public abstract class ShieldHudMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private static void sca$subOn(GuiGraphicsExtractor g, Font font, ShipEntity ship, int x, int y, CallbackInfo ci) {
        Recorder.sub(true);
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private static void sca$subOff(GuiGraphicsExtractor g, Font font, ShipEntity ship, int x, int y, CallbackInfo ci) {
        Recorder.sub(false);
    }
}
