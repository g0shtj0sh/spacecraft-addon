package fr.spacebounty.mixin;

import fr.spacebounty.Money;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pendant une lecture du solde, la réponse de /money est lue par le mod au lieu de s'afficher dans le chat. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), cancellable = true)
	private void spacebounty$read(Component message, boolean overlay, CallbackInfo info) {
		if (Money.intercept((ServerPlayer) (Object) this, message)) {
			info.cancel();
		}
	}
}
