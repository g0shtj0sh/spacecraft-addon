package fr.spacechat.mixin;

import fr.spacechat.ChatTabs;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
	/** Dans l'onglet Groupe ou une conversation, le message part en /teammsg ou en /msg. */
	@Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
	private void spacechat$route(String message, boolean addToHistory, CallbackInfo info) {
		if (ChatTabs.send((ChatScreen) (Object) this, message, addToHistory)) {
			info.cancel();
		}
	}
}
