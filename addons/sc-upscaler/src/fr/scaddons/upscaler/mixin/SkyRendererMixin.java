package fr.scaddons.upscaler.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import fr.scaddons.upscaler.moteur.PurescaleRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Le ciel (disque, soleil, lune, étoiles) garde l'image du jeu reçue à sa création au lieu de la demander à chaque fois. Sans ceci, il se dessine
 * hors de la nôtre : recouvert sans shader, et à la mauvaise taille avec un shader (bande blanche dans le ciel de BSL).
 */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
   /** 180 : lecture d'un champ (GETFIELD). */
   @ModifyExpressionValue(
      method = "*",
      at = @At(value = "FIELD", opcode = 180, target = "Lnet/minecraft/client/renderer/SkyRenderer;renderTarget:Lcom/mojang/blaze3d/pipeline/RenderTarget;")
   )
   private RenderTarget sc_upscaler$image(RenderTarget jeu) {
      RenderTarget scene = PurescaleRenderer.isInsideLevel() ? PurescaleRenderer.sceneTarget() : null;
      return scene != null ? scene : jeu;
   }
}
