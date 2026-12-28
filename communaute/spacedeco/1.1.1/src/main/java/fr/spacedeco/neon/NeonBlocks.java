package fr.spacedeco.neon;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.logic.BlockActions;
import com.spacecraft.registry.ModItems;
import fr.spacedeco.SpaceDeco;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Toutes les formes de néons, collées puis écartées. */
public final class NeonBlocks {
	private static final List<Block> ALL = new ArrayList<>();
	private static final int SHAPES = NeonShape.values().length;

	static {
		for (NeonMount mount : NeonMount.values()) {
			for (NeonShape shape : NeonShape.values()) {
				ALL.add(register(shape, mount));
			}
		}
	}

	/** Seules les enseignes retiennent quelque chose : leur texte. */
	public static final BlockEntityType<SignBlockEntity> SIGN_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, SpaceDeco.id("neon_sign"),
		FabricBlockEntityTypeBuilder.create(SignBlockEntity::new, ALL.stream().filter(block -> block instanceof SignBlock).toArray(Block[]::new)).build());
	public static final MenuType<SignMenu> SIGN_MENU = Registry.register(BuiltInRegistries.MENU, SpaceDeco.id("neon_sign"),
		new MenuType<>(SignMenu::new, FeatureFlags.VANILLA_SET));

	private NeonBlocks() {
	}

	private static Block register(NeonShape shape, NeonMount mount) {
		Identifier id = SpaceDeco.id("neon_" + mount.id() + "_" + shape.getSerializedName());
		BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
			.setId(ResourceKey.create(Registries.BLOCK, id))
			.noLootTable()
			.mapColor(MapColor.NONE)
			.requiresCorrectToolForDrops()
			.strength(1.0F, 2.0F)
			.sound(SoundType.GLASS)
			.noOcclusion()
			.lightLevel(NeonBlocks::light)
			.pushReaction(PushReaction.BLOCK)
			.isValidSpawn((state, level, pos, type) -> false)
			.isSuffocating((state, level, pos) -> false)
			.isViewBlocking((state, level, pos) -> false)
			.isRedstoneConductor((state, level, pos) -> false);
		if (shape.auto()) {
			properties.dynamicShape();
		}
		Block block = Registry.register(BuiltInRegistries.BLOCK, id, shape.single() ? new NeonBlock(properties, shape, mount)
			: shape.kind == NeonShape.Kind.SIGN ? new SignBlock(properties, shape, mount) : new BigNeonBlock(properties, shape, mount));
		Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block,
			new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix()));
		return block;
	}

	/** Il éclaire la pièce, un peu moins qu'une lampe intérieure, et sans courant. Pas fini, il reste éteint. */
	private static int light(BlockState state) {
		return BuildStage.isComplete(state) ? 10 : BuildStage.isOperational(state) ? 5 : 0;
	}

	public static List<Block> all() {
		return ALL;
	}

	public static List<Block> of(NeonMount mount) {
		return ALL.subList(mount.ordinal() * SHAPES, (mount.ordinal() + 1) * SHAPES);
	}

	public static Block get(NeonShape shape, NeonMount mount) {
		return of(mount).get(shape.ordinal());
	}

	public static void initialize() {
		BlockActions.excludeOnOff(SIGN_ENTITY);
		SignTexts.initialize();
	}

	/** Combien de fois le prix d'un néon d'une case. Une enseigne a plus de tube : un de plus. */
	private static int price(NeonShape shape) {
		return Math.max(shape.w, shape.h) + (shape.kind == NeonShape.Kind.SIGN ? 1 : 0);
	}

	public static float buildSeconds(Block block) {
		return 0.5F + price(((Neon) block).shape());
	}

	/** Du verre pour le tube, une plaque pour le rail : pas cher, on en pose beaucoup. */
	public static void recipe(ConstructionDefinitions.Builder builder, Block block) {
		int price = price(((Neon) block).shape());
		builder.with(ModItems.INTERIOR_PLATE, price)
			.with(ModItems.CONSTRUCTION_COMPONENT, price)
			.with(ModItems.BULLETPROOF_GLASS, price);
	}
}
