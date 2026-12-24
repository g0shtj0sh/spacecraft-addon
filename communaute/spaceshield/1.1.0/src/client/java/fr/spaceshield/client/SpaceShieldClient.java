package fr.spaceshield.client;

import fr.spaceshield.ShieldBlocks;
import fr.spaceshield.ShieldPayloads;
import fr.spaceshield.cloak.CloakBlocks;
import fr.spaceshield.cloak.CloakPayload;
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
		LevelRenderEvents.COLLECT_SUBMITS.register(Cloaks::collect);
		ClientPlayNetworking.registerGlobalReceiver(ShieldPayloads.State.TYPE, (state, context) -> Shields.receive(state));
		ClientPlayNetworking.registerGlobalReceiver(ShieldPayloads.Hit.TYPE, (hit, context) -> Shields.receive(hit));
		ClientPlayNetworking.registerGlobalReceiver(CloakPayload.TYPE, (state, context) -> Cloaks.receive(state));
		MenuScreens.register(ShieldBlocks.MENU, ShieldScreen::new);
		MenuScreens.register(CloakBlocks.MENU, CloakScreen::new);
	}
}
