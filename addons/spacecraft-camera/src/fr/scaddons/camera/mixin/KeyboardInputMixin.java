package fr.scaddons.camera.mixin;

import fr.scaddons.camera.VueLibre;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void sc_camera$marcher(CallbackInfo ci) {
        Input marche = VueLibre.marche(keyPresses);
        if (marche == null) return;
        keyPresses = marche;
        moveVector = new Vec2(0.0F, 1.0F);
    }
}
