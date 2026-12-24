package fr.spaceshield.client;

import fr.spaceshield.ShieldBlocks;
import fr.spaceshield.ShieldPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.gui.screens.MenuScreens;

public final class SpaceShieldClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ShipPose.init();
		ShieldMesh.init();
		LevelRenderEvents.COLLECT_SUBMITS.register(Shields::collect);
		ClientPlayNetworking.registerGlobalReceiver(ShieldPayloads.State.TYPE, (state, context) -> Shields.receive(state));
		ClientPlayNetworking.registerGlobalReceiver(ShieldPayloads.Hit.TYPE, (hit, context) -> Shields.receive(hit));
		MenuScreens.register(ShieldBlocks.MENU, ShieldScreen::new);
	}
}
