package fr.spacecraftsuit;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Enregistrement du bloc porte-scaphandre. */
public final class SuitStands {
	private static final Identifier ID = SpaceCraftSuit.id("suit_stand");
	public static final SuitStandBlock BLOCK = Registry.register(BuiltInRegistries.BLOCK, ID, new SuitStandBlock(
		BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, ID))
			.mapColor(MapColor.METAL)
			.sound(SoundType.METAL)
			.strength(1.5F, 6.0F)
			.noOcclusion()));
	public static final Item ITEM = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(BLOCK,
		new Item.Properties().setId(ResourceKey.create(Registries.ITEM, ID)).useBlockDescriptionPrefix()));
	public static final BlockEntityType<SuitStandBlockEntity> BLOCK_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(SuitStandBlockEntity::new, BLOCK).build());

	/** Désigné par son nom : charger la classe de SpaceCraft ici créerait ses objets avant l'heure. */
	private static final ResourceKey<CreativeModeTab> SPACECRAFT_TAB = ResourceKey.create(
		Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("spacecraft", "main"));

	private SuitStands() {
	}

	static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(SPACECRAFT_TAB).register(output -> output.accept(ITEM));
	}
}
