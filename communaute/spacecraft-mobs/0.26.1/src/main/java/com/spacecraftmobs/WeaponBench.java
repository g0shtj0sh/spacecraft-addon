package com.spacecraftmobs;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.Constructible;
import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.grid.power.PowerNetwork;
import com.spacecraft.ship.interact.ShipPlaceContext;
import com.spacecraftmobs.compat.BenchPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Établi d'arme : meuble de deux cases de large, où se fabriquent le fusil laser et les munitions ({@link BenchMenu}). FACING est le côté de l'avant.
 * Membre des bases et des vaisseaux (étiquette spacecraft:grid_member) ; {@link MultiCellBlock} garde ses deux moitiés ensemble à bord.
 * Il se pose avec l'outil de construction puis se soude (ConstructionListMixin) ; {@link BuildStage} dit où il en est.
 * Le modèle et ses textures sortent de etabli.py (atelier) ; l'écran dépasse dans la case du dessus.
 */
public final class WeaponBench extends HorizontalDirectionalBlock implements MultiCellBlock, Constructible {
	/** Moitié vue par le joueur placé devant. La droite est la case principale. */
	public enum Part implements StringRepresentable {
		LEFT("left"), RIGHT("right");

		private final String name;

		Part(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	public static final MapCodec<WeaponBench> CODEC = simpleCodec(WeaponBench::new);
	public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
	private static final Map<Direction, VoxelShape> RIGHT_SHAPE = Shapes.rotateHorizontal(shape(4));
	private static final Map<Direction, VoxelShape> LEFT_SHAPE = Shapes.rotateHorizontal(shape(0));

	public WeaponBench(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, Part.RIGHT).setValue(BuildStage.PROPERTY, BuildStage.COMPLETE));
	}

	private static VoxelShape shape(int screen) {
		return Shapes.or(Block.box(0, 0, 0, 16, 12, 16), Block.box(0, 12, 12, 16, 14.5, 16), Block.box(screen, 14.5, 12.5, screen + 12, 29, 14.5));
	}

	@Override
	protected MapCodec<WeaponBench> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, PART, BuildStage.PROPERTY);
	}

	private static Direction toOther(BlockState state) {
		Direction facing = state.getValue(FACING);
		return state.getValue(PART) == Part.RIGHT ? facing.getClockWise() : facing.getCounterClockWise();
	}

	private static BlockState other(BlockState state) {
		return state.setValue(PART, state.getValue(PART) == Part.RIGHT ? Part.LEFT : Part.RIGHT);
	}

	/** L'autre moitié, quelle que soit son étape : la soudure change une case après l'autre. */
	private static boolean isOther(BlockState state, BlockState neighbor) {
		return neighbor.is(state.getBlock()) && neighbor.getValue(FACING) == state.getValue(FACING) && neighbor.getValue(PART) != state.getValue(PART);
	}

	@Override
	public BlockPos mainCell(BlockState state, BlockPos pos) {
		return state.getValue(PART) == Part.RIGHT ? pos : pos.relative(toOther(state));
	}

	@Override
	public List<Cell> secondaryCells(BlockState state, BlockPos pos) {
		return state.getValue(PART) == Part.RIGHT ? List.of(new Cell(pos.relative(toOther(state)), other(state))) : List.of();
	}

	@Override
	public int cellCount(BlockState state) {
		return 2;
	}

	@Override
	public BlockState mainStateOf(BlockState state) {
		return state.setValue(PART, Part.RIGHT);
	}

	/** La case visée devient la moitié droite, ou la gauche s'il n'y a de place que de l'autre côté. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());

		if (!free(context, context.getClickedPos().above()))
			return null;

		for (Part part : new Part[]{Part.RIGHT, Part.LEFT}) {
			BlockState half = state.setValue(PART, part);
			BlockPos pos = context.getClickedPos().relative(toOther(half));

			if (free(context, pos) && free(context, pos.above()))
				return half;
		}

		return null;
	}

	private static boolean free(BlockPlaceContext context, BlockPos pos) {
		// à bord, les positions sont celles du vaisseau, pas celles du monde
		if (context instanceof ShipPlaceContext aboard)
			return aboard.ship().getBlockState(pos).canBeReplaced();

		Level level = context.getLevel();
		return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.getBlockState(pos).canBeReplaced(context);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);

		if (!level.isClientSide())
			level.setBlock(pos.relative(toOther(state)), other(state), Block.UPDATE_ALL);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		if (direction == toOther(state) && !isOther(state, neighbor))
			return Blocks.AIR.defaultBlockState();

		return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
	}

	/** En créatif, casser la moitié gauche ne doit pas faire tomber l'objet de la droite. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide() && player.preventsBlockDrops() && state.getValue(PART) == Part.LEFT) {
			BlockPos right = pos.relative(toOther(state));

			if (isOther(state, level.getBlockState(right)))
				level.setBlock(right, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
		}

		return super.playerWillDestroy(level, pos, state, player);
	}

	/** Comme les blocs de SpaceCraft : ne se casse pas à la main, il faut le démonter à la meuleuse. */
	@Override
	protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		return ConstructibleBehaviour.destroyProgress();
	}

	/** Laisse agir la soudeuse et la meuleuse. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return ConstructibleBehaviour.useItemOn(stack);
	}

	@Override
	protected void onExplosionHit(BlockState state, ServerLevel level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops) {
		if (!ConstructibleBehaviour.onExplosionHit(state, level, pos, explosion, drops))
			super.onExplosionHit(state, level, pos, explosion, drops);
	}

	/** @param valid vrai tant que l'établi est là et à portée ; à bord d'un vaisseau, voir ShipBenchMixin.
	 *  @param network le réseau électrique, relu à chaque tick. */
	public static void open(Player player, Predicate<Player> valid, Supplier<PowerNetwork> network) {
		player.openMenu(new SimpleMenuProvider((id, inventory, user) -> new BenchMenu(id, inventory, valid, network), Olivine.WEAPON_BENCH.getName()));
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!BuildStage.isOperational(state)) {
			if (level instanceof ServerLevel server)
				ConstructibleBehaviour.notFunctionalMessage(StaticGridManager.get(server).contextAt(pos), state, mainCell(state, pos), player);

			return InteractionResult.SUCCESS;
		}

		if (level instanceof ServerLevel server)
			open(player, user -> user.level() == level && level.getBlockState(pos).is(this) && BuildStage.isOperational(level.getBlockState(pos)) && user.isWithinBlockInteractionRange(pos, 4),
					() -> BenchPower.around(server, pos, pos.relative(toOther(state))));

		return InteractionResult.SUCCESS;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (BuildStage.of(state) == BuildStage.FRAME)
			return Shapes.block();

		return (state.getValue(PART) == Part.RIGHT ? RIGHT_SHAPE : LEFT_SHAPE).get(state.getValue(FACING));
	}
}
