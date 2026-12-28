package fr.spacedeco.client;

import fr.spacedeco.client.neon.Neons;
import fr.spacedeco.client.trap.Traps;
import net.fabricmc.api.ClientModInitializer;

public final class SpaceDecoClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Traps.initialize();
		Neons.initialize();
	}
}
