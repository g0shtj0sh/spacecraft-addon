package fr.spacetractor.client;

import fr.spacetractor.TractorBlocks;
import fr.spacetractor.TractorPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.gui.screens.MenuScreens;

public final class SpaceTractorClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ShipPose.init();
		BeamLight.init();
		LevelRenderEvents.COLLECT_SUBMITS.register(TractorBeams::collect);
		ClientPlayNetworking.registerGlobalReceiver(TractorPayloads.Beam.TYPE, (beam, context) -> TractorBeams.receive(beam));
		ClientPlayNetworking.registerGlobalReceiver(TractorPayloads.Held.TYPE, (held, context) -> TractorHold.receive(held));
		ClientTickEvents.START_CLIENT_TICK.register(TractorHold::tick);
		MenuScreens.register(TractorBlocks.MENU, TractorScreen::new);
	}
}
