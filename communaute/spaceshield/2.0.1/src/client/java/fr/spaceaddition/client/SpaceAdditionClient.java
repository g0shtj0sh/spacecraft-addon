package fr.spaceaddition.client;

import fr.spaceaddition.cloak.CloakBlocks;
import fr.spaceaddition.cloak.CloakPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.gui.screens.MenuScreens;

public final class SpaceAdditionClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ShipPose.init();
		CloakMesh.init();
		LevelRenderEvents.COLLECT_SUBMITS.register(Cloaks::collect);
		ClientPlayNetworking.registerGlobalReceiver(CloakPayload.TYPE, (state, context) -> Cloaks.receive(state));
		MenuScreens.register(CloakBlocks.MENU, CloakScreen::new);
	}
}
