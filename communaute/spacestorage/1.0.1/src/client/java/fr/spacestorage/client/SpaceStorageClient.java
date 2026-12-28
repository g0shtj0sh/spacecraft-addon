package fr.spacestorage.client;

import fr.spacestorage.StorageBlocks;
import fr.spacestorage.StoragePayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.gui.screens.MenuScreens;

public final class SpaceStorageClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ShipPose.init();
		LevelRenderEvents.COLLECT_SUBMITS.register(StoragePanels::collect);
		ClientPlayNetworking.registerGlobalReceiver(StoragePayloads.Panel.TYPE, (panel, context) -> StoragePanels.receive(panel));
		MenuScreens.register(StorageBlocks.MENU, StorageScreen::new);
		ClientPlayNetworking.registerGlobalReceiver(StoragePayloads.State.TYPE, (state, context) -> {
			if (context.client().gui.screen() instanceof StorageScreen screen && screen.getMenu().containerId == state.containerId()) {
				screen.receive(state);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(StoragePayloads.Contents.TYPE, (contents, context) -> {
			if (context.client().gui.screen() instanceof StorageScreen screen && screen.getMenu().containerId == contents.containerId()) {
				screen.receive(contents);
			}
		});
	}
}
