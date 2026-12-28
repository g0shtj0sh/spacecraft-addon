package fr.spaceaddition;

import fr.spaceaddition.cloak.CloakBlocks;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Space and addition, le nouveau nom de SpaceAddition. L'identifiant ne change pas : les camouflages déjà posés restent en place. */
public final class SpaceAddition implements ModInitializer {
	public static final String MOD_ID = "spaceshield";
	public static final Logger LOGGER = LoggerFactory.getLogger("Space and addition");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		Settings.load();
		CloakBlocks.initialize();
	}
}
