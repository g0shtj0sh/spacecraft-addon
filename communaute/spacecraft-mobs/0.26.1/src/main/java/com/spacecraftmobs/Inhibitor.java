package com.spacecraftmobs;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.Constructible;
import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.content.item.ConstructionToolItem;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.function.BiConsumer;

/**
 * Inhibiteur à mangeur de coque : allumé, il protège tout le vaisseau qui le porte, ou 4 chunks s'il est au sol (voir compat/Inhibitors).
 * Il se pose avec l'outil de construction puis se soude (ConstructionListMixin).
 * Il brûle de l'olivine, voir {@link InhibitorTank}. Un clic ouvre son écran ; à bord d'un vaisseau, le clic passe par ShipBenchMixin.
 */
public final class Inhibitor extends BaseEntityBlock implements Constructible {
	public static final BooleanProperty LIT = BlockStateProperties.LIT;
	public static final MapCodec<Inhibitor> CODEC = simpleCodec(Inhibitor::new);
	private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 3, 16), Block.box(3, 3, 3, 13, 15, 13));

	public Inhibitor(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LIT, false).setValue(BuildStage.PROPERTY, BuildStage.COMPLETE));
	}

	@Override
	protected MapCodec<Inhibitor> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LIT, BuildStage.PROPERTY);
	}

	/** Terminé, son modèle de bloc est vide : l'aperçu de l'outil de construction prend celui de la soudure en cours. L'étape est ensuite fixée par SpaceCraft. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return context.getItemInHand().getItem() instanceof ConstructionToolItem ? defaultBlockState().setValue(BuildStage.PROPERTY, BuildStage.PARTIAL) : defaultBlockState();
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

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new InhibitorBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Olivine.INHIBITOR_ENTITY, (world, pos, now, block) -> block.serverTick());
	}

	/** Terminé, le modèle du bloc est vide, il ne sert qu'aux débris : l'affichage est animé. */
	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!BuildStage.isOperational(state)) {
			if (level instanceof ServerLevel server)
				ConstructibleBehaviour.notFunctionalMessage(StaticGridManager.get(server).contextAt(pos), state, pos, player);

			return InteractionResult.SUCCESS;
		}

		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof InhibitorBlockEntity tank) {
			InhibitorMenu.open(player, tank, user -> user.level() == level && !tank.isRemoved() && level.getBlockEntity(pos) == tank && tank.working() && user.isWithinBlockInteractionRange(pos, 4), false);
		}

		return InteractionResult.SUCCESS;
	}

	public static void sound(Level level, Vec3 at, boolean on) {
		level.playSound(null, at.x, at.y, at.z, on ? SoundEvents.BEACON_ACTIVATE : SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.7f, 1.4f);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return BuildStage.of(state) == BuildStage.FRAME ? Shapes.block() : SHAPE;
	}
}
