package fr.spacestorage;

import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpaceStorage implements ModInitializer {
	public static final String MOD_ID = "spacestorage";
	public static final Logger LOGGER = LoggerFactory.getLogger("SpaceStorage");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		StorageConfig.load();
		StorageBlocks.initialize();
		adopt("central_storage");
	}

	/** Les blocs et les objets d'un monde fait avec « Space and addition », l'ancien mod tout-en-un, deviennent les nôtres. */
	private static void adopt(String... names) {
		for (String name : names) {
			for (Registry<?> registry : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM, BuiltInRegistries.BLOCK_ENTITY_TYPE)) {
				if (registry.containsKey(id(name))) {
					registry.addAlias(Identifier.fromNamespaceAndPath("spaceaddition", name), id(name));
				}
			}
		}
	}
}
