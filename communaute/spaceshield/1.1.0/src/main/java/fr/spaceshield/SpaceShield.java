package fr.spaceshield;

import fr.spaceshield.cloak.CloakBlocks;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpaceShield implements ModInitializer {
	public static final String MOD_ID = "spaceshield";
	public static final Logger LOGGER = LoggerFactory.getLogger("SpaceShield");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ShieldConfig.load();
		ShieldBlocks.initialize();
		CloakBlocks.initialize();
		adopt("shield_generator");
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
