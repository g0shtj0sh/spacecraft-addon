package fr.scaddons.upscaler.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.scaddons.upscaler.moteur.Bascule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sol du vaisseau perdu avec un shader et Distant Horizons. Quand le monde change d'image, Iris rattache tous ses tampons à la profondeur de
 * la nouvelle, y compris ceux de Distant Horizons, qui a la sienne. Il ne la lui rend que si son numéro de texture a changé, ce qui n'arrive pas
 * à taille égale : le terrain lointain se dessine alors par-dessus tout. Oublier ce numéro après chaque changement d'image la fait rendre.
 * Facultatif : sans Iris, sans Distant Horizons ou avec un Iris différent, rien n'est modifié.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.compat.dh.DHCompatInternal", remap = false)
public abstract class IrisLointainMixin {
   @Unique
   private int sc_upscaler$vue;

   /** 180 : lecture d'un champ (GETFIELD). */
   @ModifyExpressionValue(
      method = "reconnectDHTextures",
      at = @At(value = "FIELD", opcode = 180, target = "Lnet/irisshaders/iris/compat/dh/DHCompatInternal;storedDepthTex:I", remap = false),
      require = 0,
      remap = false
   )
   private int sc_upscaler$rendreProfondeur(int numeroTexture) {
      if (sc_upscaler$vue == Bascule.numero()) {
         return numeroTexture;
      }

      sc_upscaler$vue = Bascule.numero();
      return -1;
   }
}
