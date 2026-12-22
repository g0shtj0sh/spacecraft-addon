package fr.spacechat.mixin;

import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChatComponent.class)
public interface ChatComponentInvoker {
	@Invoker("addMessageToQueue")
	void spacechat$queue(GuiMessage message);

	@Invoker("logChatMessage")
	void spacechat$log(GuiMessage message);

	@Accessor("allMessages")
	List<GuiMessage> spacechat$all();

	@Accessor("visibleMessageFilter")
	java.util.function.Predicate<GuiMessage> spacechat$filter();

	@Accessor("trimmedMessages")
	List<?> spacechat$shown();
}
