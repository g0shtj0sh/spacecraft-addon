package fr.spacebuilder;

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
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Enregistrement du Crafteur de vaisseaux. */
public final class CrafterBlocks {
	/** Temps de soudure du Crafteur lui-même, en secondes. */
	public static final float BUILD_SECONDS = 60.0F;
	private static final Identifier ID = SpaceBuilder.id("ship_crafter");

	public static final ShipCrafterBlock CRAFTER = Registry.register(BuiltInRegistries.BLOCK, ID, new ShipCrafterBlock(
		BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, ID))
			.noLootTable()
			.mapColor(MapColor.METAL)
			.requiresCorrectToolForDrops()
			.strength(3.5F, 6.0F)
			.sound(SoundType.METAL)
			.pushReaction(PushReaction.BLOCK)
			.noOcclusion()));
	public static final Item ITEM = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(CRAFTER,
		new Item.Properties().setId(ResourceKey.create(Registries.ITEM, ID)).useBlockDescriptionPrefix()));
	public static final BlockEntityType<ShipCrafterBlockEntity> BLOCK_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(ShipCrafterBlockEntity::new, CRAFTER).build());
	public static final MenuType<ShipCrafterMenu> MENU = Registry.register(
		BuiltInRegistries.MENU, ID, new MenuType<>(ShipCrafterMenu::new, FeatureFlags.VANILLA_SET));

	private static final ResourceKey<CreativeModeTab> SPACECRAFT_TAB = ResourceKey.create(
		Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("spacecraft", "main"));

	private CrafterBlocks() {
	}

	static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(SPACECRAFT_TAB).register(output -> output.accept(ITEM));
	}

	/** Un vrai investissement : plus cher que toutes les machines de base réunies. */
	public static void recipe(ConstructionDefinitions.Builder builder) {
		builder
			.with(ModItems.STEEL_PLATE, 60)
			.with(ModItems.INTERIOR_PLATE, 20)
			.with(ModItems.CONSTRUCTION_COMPONENT, 40)
			.with(ModItems.LARGE_STEEL_TUBE, 12)
			.with(ModItems.METAL_GRID, 10)
			.with(ModItems.MOTOR, 16)
			.with(ModItems.DISPLAY, 2)
			.with(ModItems.DETECTOR_COMPONENT, 3)
			.with(ModItems.SUPERCONDUCTOR, 4)
			.critical(ModItems.COMPUTER, 21)
			.with(ModItems.STEEL_PLATE, 20);
	}
}
