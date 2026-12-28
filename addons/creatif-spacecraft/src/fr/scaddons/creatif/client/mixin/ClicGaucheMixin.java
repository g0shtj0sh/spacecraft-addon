package fr.scaddons.creatif.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.scaddons.creatif.client.BatonClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/** Bâton en main : le clic gauche fige ou libère, il ne frappe et ne casse rien. */
@Mixin(Minecraft.class)
public abstract class ClicGaucheMixin {
    @WrapMethod(method = "startAttack")
    private boolean sca$baton(Operation<Boolean> original) {
        return BatonClient.clicGauche((Minecraft) (Object) this) ? false : original.call();
    }

    @WrapMethod(method = "continueAttack")
    private void sca$batonTenu(boolean appuye, Operation<Void> original) {
        original.call(appuye && !BatonClient.enMain((Minecraft) (Object) this));
    }
}
