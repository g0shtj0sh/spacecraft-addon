package fr.scaddons.resizer.client.mixin;

import fr.scaddons.resizer.client.ModeTaille;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clic droit avec une pièce réglée : on pose la pièce entière. Avant la prise de SpaceCraft, qui poserait un seul bloc. */
@Mixin(value = Minecraft.class, remap = false, priority = 500)
abstract class ClicMixin {
    @Shadow
    private int rightClickDelay;

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void scresizer$poser(CallbackInfo ci) {
        if (!ModeTaille.poser((Minecraft) (Object) this)) return;
        rightClickDelay = 4;
        ci.cancel();
    }
}
