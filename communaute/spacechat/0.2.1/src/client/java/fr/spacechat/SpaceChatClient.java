package fr.spacechat;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.ChatScreen;

public final class SpaceChatClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, received) -> {
			String channel = ChatTabs.channelFor(params);
			ChatTabs.prepare(channel, params, signed == null ? ChatTabs.contentOf(message) : signed.decoratedContent(), sender == null ? null : sender.name());
			ChatTabs.receive(channel, true);
			return true;
		});
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (!overlay) {
				ChatTabs.receive(ChatTabs.GENERAL, false);
			}
			return true;
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof ChatScreen chat)) {
				return;
			}
			ChatTabs.opened(chat);
			ScreenEvents.afterExtract(screen).register((current, graphics, mouseX, mouseY, delta) -> ChatTabs.render(graphics, current, mouseX, mouseY));
			ScreenMouseEvents.allowMouseClick(screen).register((current, event) -> !ChatTabs.click(event));
			ScreenEvents.remove(screen).register(current -> ChatTabs.closed());
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ChatTabs.reset());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ChatTabs.reset());
	}
}
