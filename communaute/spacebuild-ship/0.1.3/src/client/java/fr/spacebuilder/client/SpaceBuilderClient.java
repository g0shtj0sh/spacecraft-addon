package fr.spacebuilder.client;

import fr.spacebuilder.CrafterBlocks;
import fr.spacebuilder.CrafterView;
import fr.spacebuilder.ShipCrafterMenu;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public final class SpaceBuilderClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		BlockEntityRenderers.register(CrafterBlocks.BLOCK_ENTITY, ShipCrafterRenderer::new);
		MenuScreens.register(CrafterBlocks.MENU, ShipCrafterScreen::new);
		ClientPlayNetworking.registerGlobalReceiver(CrafterView.TYPE, (view, context) -> {
			if (context.player().containerMenu instanceof ShipCrafterMenu menu && menu.containerId == view.containerId()) {
				menu.setView(view);
			}
		});
	}
}
