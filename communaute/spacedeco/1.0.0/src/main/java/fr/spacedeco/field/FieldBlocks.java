package fr.spacedeco.field;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
import fr.spacedeco.SpaceDeco;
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
import net.minecraft.world.level.material.PushReaction;

/** Le champ de force de hangar : le cadre (à construire) et le voile (posé par le cadre). */
public final class FieldBlocks {
	public static final float BUILD_SECONDS = 6.0F;
	private static final Identifier FRAME_ID = SpaceDeco.id("force_field_frame");
	private static final Identifier VEIL_ID = SpaceDeco.id("force_field");

	public static final FieldFrameBlock FRAME = Registry.register(BuiltInRegistries.BLOCK, FRAME_ID, new FieldFrameBlock(
		BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, FRAME_ID))
			.noLootTable()
			.mapColor(MapColor.METAL)
			.requiresCorrectToolForDrops()
			.strength(3.5F, 6.0F)
			.sound(SoundType.METAL)
			.pushReaction(PushReaction.BLOCK)
			.lightLevel(state -> state.getValue(FieldFrameBlock.LIT) ? 15 : 0)));
	public static final Item FRAME_ITEM = Registry.register(BuiltInRegistries.ITEM, FRAME_ID, new BlockItem(FRAME,
		new Item.Properties().setId(ResourceKey.create(Registries.ITEM, FRAME_ID)).useBlockDescriptionPrefix()));
	/** Ni collision ni prise pour la main. Une explosion le perce un instant : le cadre le referme. */
	public static final FieldVeilBlock VEIL = Registry.register(BuiltInRegistries.BLOCK, VEIL_ID, new FieldVeilBlock(
		BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, VEIL_ID))
			.noLootTable()
			.noCollision()
			.noOcclusion()
			.strength(-1.0F, 0.0F)
			.sound(SoundType.AMETHYST)
			.pushReaction(PushReaction.BLOCK)
			.isValidSpawn((state, level, pos, type) -> false)
			.lightLevel(state -> 7)));
	public static final BlockEntityType<FieldFrameBlockEntity> FRAME_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE, FRAME_ID, FabricBlockEntityTypeBuilder.create(FieldFrameBlockEntity::new, FRAME).build());

	private static final ResourceKey<CreativeModeTab> SPACECRAFT_TAB = ResourceKey.create(
		Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("spacecraft", "main"));

	private FieldBlocks() {
	}

	public static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(SPACECRAFT_TAB).register(output -> output.accept(FRAME_ITEM));
	}

	/** Par bloc de cadre. Un tour complet revient un peu plus cher que la porte de hangar du même passage. */
	public static void recipe(ConstructionDefinitions.Builder builder) {
		builder
			.with(ModItems.STEEL_PLATE, 1)
			.with(ModItems.CONSTRUCTION_COMPONENT, 1)
			.with(ModItems.SMALL_STEEL_TUBE, 1)
			.with(ModItems.SUPERCONDUCTOR, 1)
			.critical(ModItems.COMPUTER, 1)
			.with(ModItems.STEEL_PLATE, 1);
	}
}
