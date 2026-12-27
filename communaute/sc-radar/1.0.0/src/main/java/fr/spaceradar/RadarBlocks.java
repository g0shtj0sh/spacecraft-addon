package fr.spaceradar;

import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Le radar : un socle de 2 × 2 cases, haut de 3, et sa parabole qui tourne. */
public final class RadarBlocks {
	public static final float BUILD_SECONDS = 20.0F;

	/** Le socle est dans les cases du bas, la parabole au-dessus. Elle dépasse un peu, comme un canon de tourelle. */
	static final MultiCellSpec SPEC = MultiCellSpec.box(2, 3, 2)
		.upright()
		.main(0, 0, 0)
		.collision(
			0, 0, 0, 32, 6, 32,
			2, 6, 4, 30, 18, 30,
			9, 18, 11, 23, 30, 25,
			3, 30, 10, 29, 46, 26)
		.allLightPassing()
		.build();

	public static final Block RADAR = block("radar", RadarBlock::new, metal().requiresCorrectToolForDrops().strength(3.5F, 6.0F).noOcclusion().forceSolidOn()
		.pushReaction(PushReaction.BLOCK).lightLevel(state -> state.getValue(RadarBlock.LIT) && !MultiCellBlock.isSecondary(state) ? 7 : 0));
	/** La parabole, dessinée à part pour pouvoir tourner : en marche, éteinte, abîmée, en construction. */
	public static final Block HEAD = block("radar_head", Block::new, metal().noOcclusion());
	public static final Block HEAD_OFF = block("radar_head_off", Block::new, metal().noOcclusion());
	public static final Block HEAD_DAMAGED = block("radar_head_damaged", Block::new, metal().noOcclusion());
	public static final Block HEAD_PARTIAL = block("radar_head_partial", Block::new, metal().noOcclusion());

	public static final Item RADAR_ITEM = Registry.register(BuiltInRegistries.ITEM, SpaceRadar.id("radar"), new BlockItem(RADAR,
		new Item.Properties().setId(ResourceKey.create(Registries.ITEM, SpaceRadar.id("radar"))).useBlockDescriptionPrefix()));

	public static final BlockEntityType<RadarBlockEntity> RADAR_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE, SpaceRadar.id("radar"), FabricBlockEntityTypeBuilder.create(RadarBlockEntity::new, RADAR).build());

	public static final MenuType<RadarMenu> MENU = Registry.register(
		BuiltInRegistries.MENU, SpaceRadar.id("radar"), new MenuType<>(RadarMenu::new, FeatureFlags.VANILLA_SET));

	/** La parabole qui tourne, l'allumage, l'arrêt, et l'écho d'une grille trouvée. */
	public static final SoundEvent TURN = sound("radar.turn"), START = sound("radar.start"), STOP = sound("radar.stop"), ECHO = sound("radar.echo");

	private RadarBlocks() {
	}

	private static BlockBehaviour.Properties metal() {
		return BlockBehaviour.Properties.of().noLootTable().mapColor(MapColor.METAL).sound(SoundType.METAL);
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		Identifier id = SpaceRadar.id(name);
		return Registry.register(BuiltInRegistries.BLOCK, id, factory.apply(properties.setId(ResourceKey.create(Registries.BLOCK, id))));
	}

	private static SoundEvent sound(String name) {
		return Registry.register(BuiltInRegistries.SOUND_EVENT, SpaceRadar.id(name), SoundEvent.createVariableRangeEvent(SpaceRadar.id(name)));
	}

	static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("spacecraft", "main")))
			.register(output -> output.accept(RADAR_ITEM));
	}

	/** Entre la grande antenne et la tourelle : beaucoup de radio et de détection, un moteur pour la parabole. */
	public static void recipe(ConstructionDefinitions.Builder builder) {
		builder
			.with(ModItems.STEEL_PLATE, 8)
			.with(ModItems.CONSTRUCTION_COMPONENT, 6)
			.with(ModItems.MOTOR, 2)
			.with(ModItems.SUPERCONDUCTOR, 4)
			.with(ModItems.DETECTOR_COMPONENT, 8)
			.with(ModItems.COMPUTER, 4)
			.critical(ModItems.RADIO_COMPONENT, 8)
			.with(ModItems.STEEL_PLATE, 4);
	}
}
