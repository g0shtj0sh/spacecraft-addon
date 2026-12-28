package fr.spacetractor;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
import com.spacecraft.ship.physics.ShipForces;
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

public final class TractorBlocks {
	public static final float BUILD_SECONDS = 15.0F;
	private static final Identifier ID = SpaceTractor.id("tractor_beam");

	public static final TractorBlock TRACTOR = Registry.register(BuiltInRegistries.BLOCK, ID, new TractorBlock(
		BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, ID))
			.noLootTable()
			.mapColor(MapColor.METAL)
			.requiresCorrectToolForDrops()
			.strength(3.5F, 6.0F)
			.sound(SoundType.METAL)
			.noOcclusion()
			.pushReaction(PushReaction.BLOCK)
			.lightLevel(state -> switch (state.getValue(TractorBlock.BEAM)) {
				case OFF -> 0;
				case IDLE -> 4;
				case ACTIVE -> 11;
			})));

	public static final Item TRACTOR_ITEM = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(TRACTOR,
		new Item.Properties().setId(ResourceKey.create(Registries.ITEM, ID)).useBlockDescriptionPrefix()));

	public static final BlockEntityType<TractorBlockEntity> TRACTOR_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(TractorBlockEntity::new, TRACTOR).build());

	public static final MenuType<TractorMenu> MENU = Registry.register(
		BuiltInRegistries.MENU, ID, new MenuType<>(TractorMenu::new, FeatureFlags.VANILLA_SET));

	private TractorBlocks() {
	}

	public static void initialize() {
		TractorPayloads.initialize();
		ShipForces.register(new TractorForces());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> TractorForces.clear());
		CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("spacecraft", "main")))
			.register(output -> output.accept(TRACTOR_ITEM));
	}

	/** Plus cher qu'un générateur de gravité (2 composants de gravité) : il en faut 4, et des supraconducteurs. */
	public static void recipe(ConstructionDefinitions.Builder builder) {
		builder
			.with(ModItems.STEEL_PLATE, 4)
			.with(ModItems.CONSTRUCTION_COMPONENT, 6)
			.with(ModItems.LARGE_STEEL_TUBE, 2)
			.with(ModItems.MOTOR, 2)
			.with(ModItems.SUPERCONDUCTOR, 4)
			.with(ModItems.DETECTOR_COMPONENT, 2)
			.with(ModItems.COMPUTER, 4)
			.critical(ModItems.GRAVITY_COMPONENT, 4)
			.with(ModItems.STEEL_PLATE, 2);
	}
}
