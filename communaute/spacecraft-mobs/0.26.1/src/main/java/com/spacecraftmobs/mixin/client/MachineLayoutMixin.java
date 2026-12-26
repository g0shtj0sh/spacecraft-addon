package com.spacecraftmobs.mixin.client;

import com.spacecraft.content.menu.MachineLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Elargit le panneau de l'assembleur, pour loger la barre de defilement a droite des recettes. */
@Mixin(MachineLayout.class)
public abstract class MachineLayoutMixin {
    @Inject(method = "imageWidth", at = @At("RETURN"), cancellable = true)
    private void spacecraftMobs$roomForScrollbar(CallbackInfoReturnable<Integer> info) {
        if ((Object) this == MachineLayout.ASSEMBLER) info.setReturnValue(info.getReturnValueI() + 14);
    }
}
