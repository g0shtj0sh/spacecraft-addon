package fr.spaceaddition.cloak;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
import fr.spaceaddition.SpaceAddition;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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

public final class CloakBlocks {
	public static final float BUILD_SECONDS = 25.0F;
	private static final Identifier ID = SpaceAddition.id("cloak_generator");
	public static final CloakBlock CLOAK = Registry.register(BuiltInRegistries.BLOCK, ID, new CloakBlock(
		BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, ID))
			.noLootTable()
			.mapColor(MapColor.METAL)
			.requiresCorrectToolForDrops()
			.strength(3.5F, 6.0F)
			.sound(SoundType.METAL)
			.noOcclusion()
			.pushReaction(PushReaction.BLOCK)
			.lightLevel(state -> state.getValue(CloakBlock.LIT) ? 7 : 0)));
	public static final Item CLOAK_ITEM = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(CLOAK,
		new Item.Properties().setId(ResourceKey.create(Registries.ITEM, ID)).useBlockDescriptionPrefix()));
	public static final BlockEntityType<CloakBlockEntity> CLOAK_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(CloakBlockEntity::new, CLOAK).build());
	public static final MenuType<CloakMenu> MENU = Registry.register(
		BuiltInRegistries.MENU, ID, new MenuType<>(CloakMenu::new, FeatureFlags.VANILLA_SET));

	private CloakBlocks() {
	}

	public static void initialize() {
		CloakPayload.initialize();
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> CloakBlockEntity.clear());
		CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("spacecraft", "main")))
			.register(output -> output.accept(CLOAK_ITEM));
	}

	/** Un gros bloc, cher surtout en électronique : ordinateurs, radio et détecteurs. */
	public static void recipe(ConstructionDefinitions.Builder builder) {
		builder
			.with(ModItems.STEEL_PLATE, 6)
			.with(ModItems.CONSTRUCTION_COMPONENT, 8)
			.with(ModItems.SMALL_STEEL_TUBE, 6)
			.with(ModItems.POWER_CELL, 8)
			.with(ModItems.SUPERCONDUCTOR, 14)
			.with(ModItems.RADIO_COMPONENT, 6)
			.with(ModItems.COMPUTER, 12)
			.critical(ModItems.DETECTOR_COMPONENT, 10)
			.with(ModItems.BULLETPROOF_GLASS, 6)
			.with(ModItems.STEEL_PLATE, 4);
	}
}
