package fr.spacecraftsuit.client;

import fr.spacecraftsuit.SuitStands;
import fr.spacecraftsuit.client.gui.SuitTabs;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

public final class SpaceCraftSuitClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new SuitLayer(avatar));
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(ClientLooks::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(ClientLooks::reset));
		BlockEntityRendererRegistry.register(SuitStands.BLOCK_ENTITY, SuitStandRenderer::new);
		SuitTabs.initialize();
	}
}
