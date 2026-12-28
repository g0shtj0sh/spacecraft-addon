package fr.scaddons.upscaler.mixin;

import fr.scaddons.upscaler.Mesure;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Deux lectures d'horloge par image, autour de l'attente que le jeu fait déjà. Facultatif : si un autre mod change cet endroit, seul le compteur en souffre. */
@Mixin(Minecraft.class)
public abstract class MesureMixin {
   @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;submit()V"), require = 0)
   private void sc_upscaler$avantAttente(CallbackInfo ci) {
      Mesure.avantAttente();
   }

   @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;endFrame()V"), require = 0)
   private void sc_upscaler$apresAttente(CallbackInfo ci) {
      Mesure.apresAttente();
   }
}
