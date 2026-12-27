package fr.scaddons.resizer.client.mixin;

import fr.scaddons.resizer.client.ModeTaille;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La touche O avec une pièce réglable en main ; pendant le réglage seulement, les flèches du clavier changent la taille : rien d'autre ne les reçoit. */
@Mixin(value = KeyboardHandler.class, remap = false)
abstract class ClavierMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void scresizer$touche(long fenetre, int action, KeyEvent touche, CallbackInfo ci) {
        if (action != 0 && ModeTaille.touche(touche, action == 1)) ci.cancel();
    }
}
