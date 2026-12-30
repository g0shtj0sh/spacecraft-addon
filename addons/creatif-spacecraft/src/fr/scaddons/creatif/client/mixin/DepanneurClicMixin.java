package fr.scaddons.creatif.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.scaddons.creatif.client.depanneur.DepanneurClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/** Dépanneur en main : le clic droit vérifie avant toute action du bloc, le clic gauche ouvre la fiche et ne casse rien. */
@Mixin(Minecraft.class)
public abstract class DepanneurClicMixin {
	@WrapMethod(method = "startUseItem")
	private void sca$verifier(Operation<Void> original) {
		if (!DepanneurClient.clicDroit((Minecraft) (Object) this)) original.call();
	}

	@WrapMethod(method = "startAttack")
	private boolean sca$fiche(Operation<Boolean> original) {
		return DepanneurClient.clicGauche((Minecraft) (Object) this) ? false : original.call();
	}

	@WrapMethod(method = "continueAttack")
	private void sca$jamaisCasser(boolean appuye, Operation<Void> original) {
		original.call(appuye && !DepanneurClient.enMain((Minecraft) (Object) this));
	}
}
