package fr.spacestorage;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

public final class StorageBlocks {
	public static final float BUILD_SECONDS = 8.0F;
	private static final Identifier ID = SpaceStorage.id("central_storage");

	public static final StorageBlock STORAGE = Registry.register(BuiltInRegistries.BLOCK, ID, new StorageBlock(
		BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, ID))
			.noLootTable()
			.mapColor(MapColor.METAL)
			.requiresCorrectToolForDrops()
			.strength(3.5F, 6.0F)
			.sound(SoundType.METAL)
			.noOcclusion()
			.pushReaction(PushReaction.BLOCK)
			.lightLevel(state -> state.getValue(StorageBlock.LIT) ? 6 : 0)));
	public static final Item STORAGE_ITEM = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(STORAGE,
		new Item.Properties().setId(ResourceKey.create(Registries.ITEM, ID)).useBlockDescriptionPrefix()));
	public static final BlockEntityType<StorageBlockEntity> STORAGE_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(StorageBlockEntity::new, STORAGE).build());
	public static final MenuType<StorageMenu> MENU = Registry.register(
		BuiltInRegistries.MENU, ID, new MenuType<>(StorageMenu::new, FeatureFlags.VANILLA_SET));

	private StorageBlocks() {
	}

	public static void initialize() {
		StoragePayloads.initialize();
		CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("spacecraft", "main")))
			.register(output -> output.accept(STORAGE_ITEM));
	}

	/** Plus cher qu'un grand conteneur : il ne stocke rien, mais il ouvre tout le réseau d'un coup. */
	public static void recipe(ConstructionDefinitions.Builder builder) {
		builder
			.with(ModItems.INTERIOR_PLATE, 4)
			.with(ModItems.CONSTRUCTION_COMPONENT, 4)
			.with(ModItems.SMALL_STEEL_TUBE, 4)
			.with(ModItems.MOTOR, 1)
			.with(ModItems.DISPLAY, 2)
			.critical(ModItems.COMPUTER, 4)
			.with(ModItems.INTERIOR_PLATE, 2);
	}
}
