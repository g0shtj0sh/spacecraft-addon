package fr.scaddons.socle.mixin;

import com.spacecraft.blueprint.composition.BlockRole;
import com.spacecraft.blueprint.composition.BlockRoles;
import fr.scaddons.socle.verre.FormesVerre;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fiche d'un plan : nos vitres comptent comme la vitre de SpaceCraft (blindage), pas comme « autre ». */
@Mixin(value = BlockRoles.class, remap = false)
public abstract class BlockRolesMixin {
    @Inject(method = "of(Ljava/lang/String;Ljava/lang/String;)Lcom/spacecraft/blueprint/composition/BlockRole;", at = @At("HEAD"), cancellable = true)
    private static void sca$vitres(String espace, String chemin, CallbackInfoReturnable<BlockRole> cir) {
        if ((espace.equals(FormesVerre.ADDON) || espace.equals(FormesVerre.PAINTER)) && chemin.startsWith("glass")) cir.setReturnValue(BlockRole.ARMOR);
    }
}
