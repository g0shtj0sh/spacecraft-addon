package fr.scaddons.upscaler.mixin;

import fr.scaddons.upscaler.Comparer;
import java.util.List;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** La colonne de gauche de F3, juste avant son dessin. Facultatif : si un autre mod change cet endroit, seule notre ligne manque. */
@Mixin(DebugScreenOverlay.class)
public abstract class F3Mixin {
   @ModifyArg(
      method = "extractRenderState",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;extractLines(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Ljava/util/List;Z)V",
         ordinal = 0
      ),
      index = 1,
      require = 0
   )
   private List<String> sc_upscaler$ligne(List<String> gauche) {
      Comparer.dansF3(gauche);
      return gauche;
   }
}
