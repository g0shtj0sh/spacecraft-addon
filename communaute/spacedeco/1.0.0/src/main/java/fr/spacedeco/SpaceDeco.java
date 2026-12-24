package fr.spacedeco;

import fr.spacedeco.field.FieldBlocks;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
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
		DecoConfig.load();
		FieldBlocks.initialize();
		adopt("force_field_frame", "force_field");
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
