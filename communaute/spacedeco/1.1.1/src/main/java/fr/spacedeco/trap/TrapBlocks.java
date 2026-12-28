package fr.spacedeco.trap;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.logic.ActionCall;
import com.spacecraft.logic.ActionDef;
import com.spacecraft.logic.ArgType;
import com.spacecraft.logic.BlockActions;
import com.spacecraft.logic.PropertyDef;
import com.spacecraft.logic.PropertyRegistry;
import com.spacecraft.registry.ModItems;
import fr.spacedeco.SpaceDeco;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Les quarante-huit trappes : seize modèles, en 1x1, 2x2 et 3x3. */
public final class TrapBlocks {
	public static final int SIZES = 3;
	/** Rangées par taille, puis par modèle. */
	private static final List<TrapBlock> ALL = new ArrayList<>();

	static {
		for (int size = 1; size <= SIZES; size++) {
			for (TrapStyle style : TrapStyle.values()) {
				ALL.add(register(style, size));
			}
		}
	}

	public static final BlockEntityType<TrapBlockEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, SpaceDeco.id("trap"),
		FabricBlockEntityTypeBuilder.create(TrapBlockEntity::new, ALL.toArray(Block[]::new)).build());

	private TrapBlocks() {
	}

	private static TrapBlock register(TrapStyle style, int size) {
		Identifier id = SpaceDeco.id("trap_" + style.getSerializedName() + "_" + size);
		TrapBlock block = Registry.register(BuiltInRegistries.BLOCK, id, new TrapBlock(BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, id))
			.noLootTable()
			.mapColor(MapColor.METAL)
			.requiresCorrectToolForDrops()
			.strength(3.5F, 6.0F)
			.sound(SoundType.METAL)
			.pushReaction(PushReaction.BLOCK)
			.isValidSpawn((state, level, pos, type) -> false), style, size));
		Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block,
			new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix()));
		return block;
	}

	public static List<TrapBlock> all() {
		return ALL;
	}

	public static List<TrapBlock> ofSize(int size) {
		int n = TrapStyle.values().length;
		return ALL.subList((size - 1) * n, size * n);
	}

	public static TrapBlock get(TrapStyle style, int size) {
		return ofSize(size).get(style.ordinal());
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(TrapMotion.TYPE, TrapMotion.CODEC);
		BlockActions.register(ENTITY, List.of(
			ActionDef.of("open", ArgType.NONE, call -> command(call, true)),
			ActionDef.of("close", ArgType.NONE, call -> command(call, false)),
			ActionDef.of("toggle", ArgType.NONE, call -> call.block() instanceof TrapBlockEntity trap && command(call, !trap.isOpen())),
			ActionDef.of("redstone_toggle", ArgType.NONE, call -> call.block() instanceof TrapBlockEntity trap && trap.setRedstone(!trap.reactsToRedstone()))));
		PropertyRegistry.register(ENTITY, List.of(
			PropertyDef.bool("open", be -> be instanceof TrapBlockEntity trap && trap.isOpen()),
			PropertyDef.bool("redstone", be -> be instanceof TrapBlockEntity trap && trap.reactsToRedstone())));
	}

	private static boolean command(ActionCall call, boolean open) {
		return call.block() instanceof TrapBlockEntity trap && trap.command(call.context(), open, null);
	}

	public static float buildSeconds(int size) {
		return size == 1 ? 3.0F : size == 2 ? 6.0F : 10.0F;
	}

	/** Le prix suit la taille. À passage égal, une trappe revient un peu plus cher que la porte de SpaceCraft : un moteur par côté. */
	public static void recipe(ConstructionDefinitions.Builder builder, int size) {
		int cells = size * size;
		builder.with(ModItems.STEEL_PLATE, cells)
			.with(ModItems.INTERIOR_PLATE, 1 + cells)
			.with(ModItems.CONSTRUCTION_COMPONENT, 1 + cells)
			.with(ModItems.SMALL_STEEL_TUBE, size)
			.with(ModItems.MOTOR, size)
			.critical(ModItems.COMPUTER, 1)
			.with(ModItems.STEEL_PLATE, size);
	}
}
