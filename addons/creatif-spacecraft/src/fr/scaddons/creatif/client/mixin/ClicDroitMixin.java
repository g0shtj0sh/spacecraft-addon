package fr.scaddons.creatif.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.scaddons.creatif.client.BatonClient;
import fr.scaddons.creatif.client.SuppressionClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/** WrapMethod : enveloppe aussi le mixin de SpaceCraft placé au début de startUseItem, quel que soit l'ordre de chargement. */
@Mixin(Minecraft.class)
public abstract class ClicDroitMixin {
    @WrapMethod(method = "startUseItem")
    private void sca$supprimerVaisseau(Operation<Void> original) {
        Minecraft mc = (Minecraft) (Object) this;
        if (!BatonClient.clicDroit(mc) && !SuppressionClient.clic(mc)) original.call();
    }
}
