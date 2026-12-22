package fr.spacechat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.spacechat.ChatTabs;
import java.util.function.Predicate;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
	/** Le texte propre : pseudo en couleur, puis le message. */
	@ModifyVariable(method = "addPlayerMessage", at = @At("HEAD"), argsOnly = true)
	private net.minecraft.network.chat.Component spacechat$text(net.minecraft.network.chat.Component message) {
		return ChatTabs.text(message);
	}

	/** Étiquette chaque message de joueur avec son onglet. */
	@ModifyVariable(method = "addPlayerMessage", at = @At("HEAD"), argsOnly = true)
	private GuiMessageTag spacechat$tag(GuiMessageTag tag) {
		return ChatTabs.tag(tag);
	}

	/**
	 * Minecraft jette un message que le filtre cache. Ici on le garde quand même en mémoire :
	 * il réapparaît quand on revient sur son onglet.
	 */
	@WrapOperation(method = "addMessage", at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"))
	private boolean spacechat$keepHidden(Predicate<Object> filter, Object message, Operation<Boolean> original) {
		boolean shown = original.call(filter, message);
		if (!shown && message instanceof GuiMessage hidden) {
			ChatComponentInvoker self = (ChatComponentInvoker) this;
			self.spacechat$log(hidden);
			self.spacechat$queue(hidden);
		}
		return shown;
	}
}
