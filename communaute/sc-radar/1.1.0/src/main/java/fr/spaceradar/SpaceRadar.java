package fr.spaceradar;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;

public final class SpaceRadar implements ModInitializer {
	public static final String MOD_ID = "spaceradar";

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		RadarBlocks.initialize();
		RadarPayloads.initialize();
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> OreIndex.clear());
	}
}
