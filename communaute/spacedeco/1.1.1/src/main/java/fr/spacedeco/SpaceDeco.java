package fr.spacedeco;

import fr.spacedeco.neon.NeonBlocks;
import fr.spacedeco.trap.TrapBlocks;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpaceDeco implements ModInitializer {
	public static final String MOD_ID = "spacedeco";
	public static final Logger LOGGER = LoggerFactory.getLogger("SpaceDeco");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		TrapBlocks.initialize();
		NeonBlocks.initialize();
		DecoTab.initialize();
	}
}
