package fr.spaceshield;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.SEEntityBlock;
import com.spacecraft.grid.GridContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Le générateur de bouclier : une cage où tourne un cœur bleu quand il est allumé. */
public final class ShieldBlock extends SEEntityBlock {
	public static final MapCodec<ShieldBlock> CODEC = simpleCodec(ShieldBlock::new);
	/** Allumé : le cœur du modèle laisse la place à celui qui tourne. */
	public static final BooleanProperty LIT = BooleanProperty.create("lit");

	public ShieldBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LIT, false));
	}

	@Override
	protected MapCodec<ShieldBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(LIT);
	}

	@Override
	public InteractionResult useInGrid(GridContext context, BlockState state, BlockPos gridPos, Player player, BlockHitResult hitResult) {
		if (openConfigOnSneak(context, gridPos, player)) {
			return InteractionResult.SUCCESS;
		}
		if (!context.isFunctional(gridPos) || !(context.getBlockEntity(gridPos) instanceof ShieldBlockEntity shield)) {
			return super.useInGrid(context, state, gridPos, player, hitResult);
		}
		if (player instanceof ServerPlayer one) {
			ShieldMenu.open(one, context, shield);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new ShieldBlockEntity(pos, state);
	}
}
