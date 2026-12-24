package fr.spaceshield;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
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

public final class ShieldBlocks {
	public static final float BUILD_SECONDS = 30.0F;
	private static final Identifier ID = SpaceShield.id("shield_generator");

	public static final ShieldBlock SHIELD = Registry.register(BuiltInRegistries.BLOCK, ID, new ShieldBlock(
		BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, ID))
			.noLootTable()
			.mapColor(MapColor.METAL)
			.requiresCorrectToolForDrops()
			.strength(3.5F, 6.0F)
			.sound(SoundType.METAL)
			.noOcclusion()
			.pushReaction(PushReaction.BLOCK)
			.lightLevel(state -> state.getValue(ShieldBlock.LIT) ? 10 : 0)));

	public static final Item SHIELD_ITEM = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(SHIELD,
		new Item.Properties().setId(ResourceKey.create(Registries.ITEM, ID)).useBlockDescriptionPrefix()));

	public static final BlockEntityType<ShieldBlockEntity> SHIELD_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(ShieldBlockEntity::new, SHIELD).build());

	public static final MenuType<ShieldMenu> MENU = Registry.register(
		BuiltInRegistries.MENU, ID, new MenuType<>(ShieldMenu::new, FeatureFlags.VANILLA_SET));

	private ShieldBlocks() {
	}

	public static void initialize() {
		ShieldPayloads.initialize();
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ShieldBlockEntity.clear());
		CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("spacecraft", "main")))
			.register(output -> output.accept(SHIELD_ITEM));
	}

	/** Le bloc le plus cher du mod : entre une batterie avancée et un gros propulseur ionique. */
	public static void recipe(ConstructionDefinitions.Builder builder) {
		builder
			.with(ModItems.STEEL_PLATE, 8)
			.with(ModItems.CONSTRUCTION_COMPONENT, 10)
			.with(ModItems.MOTOR, 4)
			.with(ModItems.POWER_CELL, 12)
			.with(ModItems.SUPERCONDUCTOR, 16)
			.with(ModItems.THRUSTER_COMPONENT, 4)
			.with(ModItems.COMPUTER, 8)
			.critical(ModItems.GRAVITY_COMPONENT, 8)
			.with(ModItems.BULLETPROOF_GLASS, 4)
			.with(ModItems.STEEL_PLATE, 4);
	}
}
