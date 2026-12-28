package fr.spacebuilder;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpaceBuilder implements ModInitializer {
	public static final String MOD_ID = "spacebuilder";
	public static final Logger LOGGER = LoggerFactory.getLogger("SpaceBuilder");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		CrafterConfig.load();
		CrafterBlocks.initialize();
		PayloadTypeRegistry.clientboundPlay().register(CrafterView.TYPE, CrafterView.CODEC);
	}
}
