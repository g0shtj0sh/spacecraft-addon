package com.spacecraftmobs;

import com.spacecraftmobs.compat.Inhibitors;
import com.spacecraftmobs.compat.Nests;
import com.spacecraft.grid.construction.BuildStage;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.Set;
import java.util.function.Function;

/**
 * Olivine : amas de cristaux qui poussent sur certains astéroïdes (voir {@link Nests}), bloc de stockage, commande /olivine.
 * Les deux minerais ne sont plus générés : ils restent enregistrés pour les mondes qui en contiennent.
 */
public final class Olivine {
	public static final Block ORE = block("olivine_ore", properties -> new DropExperienceBlock(UniformInt.of(1, 3), properties), ore(MapColor.STONE, 3, SoundType.STONE));
	public static final Block DEEPSLATE_ORE = block("deepslate_olivine_ore", properties -> new DropExperienceBlock(UniformInt.of(1, 3), properties), ore(MapColor.DEEPSLATE, 4.5f, SoundType.DEEPSLATE));
	public static final Block RAW_BLOCK = block("raw_olivine_block", Block::new, ore(MapColor.COLOR_LIGHT_GREEN, 5, SoundType.STONE).strength(5, 6));
	/** Amas de cristaux : il pousse sur la roche, c'est lui qu'on casse. L'objet garde l'identifiant de l'ancienne olivine brute. */
	public static final Block CRYSTAL = Registry.register(BuiltInRegistries.BLOCK, SpaceCraftMobs.id("olivine_crystal"), new AmethystClusterBlock(12, 10,
			BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, SpaceCraftMobs.id("olivine_crystal"))).mapColor(MapColor.COLOR_LIGHT_GREEN).forceSolidOn().noOcclusion()
					.requiresCorrectToolForDrops().strength(3, 3).sound(SoundType.AMETHYST_CLUSTER).lightLevel(state -> 7).pushReaction(PushReaction.DESTROY)));
	public static final Item RAW = item("raw_olivine", properties -> new BlockItem(CRYSTAL, properties), new Item.Properties());
	/** Composant du fusil laser. Les deux se fabriquent à l'établi d'arme, voir {@link BenchMenu}. */
	public static final Item LENS = item("olivine_lens", Item::new, new Item.Properties());

	public static final Block WEAPON_BENCH = block("weapon_bench", WeaponBench::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6)
			.sound(SoundType.METAL).noOcclusion().lightLevel(state -> BuildStage.isOperational(state) ? 9 : 0).pushReaction(PushReaction.BLOCK));

	public static final Block INHIBITOR = block("inhibitor", Inhibitor::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6)
			.sound(SoundType.METAL).noOcclusion().lightLevel(state -> state.getValue(Inhibitor.LIT) ? 11 : 0).pushReaction(PushReaction.BLOCK));
	public static final BlockEntityType<InhibitorBlockEntity> INHIBITOR_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, SpaceCraftMobs.id("inhibitor"),
			new BlockEntityType<>(InhibitorBlockEntity::new, Set.of(INHIBITOR)));

	private Olivine() {
	}

	private static BlockBehaviour.Properties ore(MapColor color, float hardness, SoundType sound) {
		return BlockBehaviour.Properties.of().mapColor(color).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(hardness, 3).sound(sound);
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, SpaceCraftMobs.id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
		item(name, p -> new BlockItem(block, p), new Item.Properties().useBlockDescriptionPrefix());
		return block;
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, SpaceCraftMobs.id(name));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));

		if (item instanceof BlockItem block)
			block.registerBlocks(Item.BY_BLOCK, item);

		return item;
	}

	/** Vrai pour l'olivine à récolter : amas de cristaux, et anciens minerais. */
	private static boolean harvest(BlockState state) {
		return state.is(CRYSTAL) || state.is(ORE) || state.is(DEEPSLATE_ORE);
	}

	static void initialize() {
		BenchMenu.initialize();
		InhibitorMenu.initialize();
		Inhibitors.initialize();
		// Récolte à la main seulement : la foreuse de vaisseau de SpaceCraft, comme toute machine, casse au nom d'un faux joueur et demande avant.
		// La foreuse à main casse au nom du vrai joueur, avec le butin d'une pioche en diamant.
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !(player instanceof FakePlayer && harvest(state)));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("olivine")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(command -> {
					CommandSourceStack source = command.getSource();
					Nests.Nest nest = Nests.nearest(source.getLevel(), source.getPosition(), 6000);

					if (nest == null) {
						source.sendFailure(Component.translatable("message.spacecraft_mobs.olivine_aucune"));
						return 0;
					}

					BlockPos pos = nest.surface();
					source.sendSuccess(() -> Component.translatable("message.spacecraft_mobs.olivine_ici", pos.getX(), pos.getY(), pos.getZ(), Math.round(Math.sqrt(pos.distToCenterSqr(source.getPosition())))), false);
					return 1;
				})));
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, SpaceCraftMobs.id("minerais"), FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup." + SpaceCraftMobs.MODID + ".minerais"))
				.icon(() -> new ItemStack(RAW))
				.displayItems((parameters, output) -> {
					output.accept(RAW);
					output.accept(RAW_BLOCK);
					output.accept(LENS);
					output.accept(WEAPON_BENCH);
					output.accept(INHIBITOR);
				})
				.build());
	}
}
