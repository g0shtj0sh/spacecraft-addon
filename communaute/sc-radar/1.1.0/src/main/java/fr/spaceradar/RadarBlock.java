package fr.spaceradar;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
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

public final class RadarBlock extends FootprintEntityBlock {
	public static final MapCodec<RadarBlock> CODEC = simpleCodec(RadarBlock::new);
	/** En marche : la parabole tourne. */
	public static final BooleanProperty LIT = BooleanProperty.create("lit");

	public RadarBlock(Properties properties) {
		super(properties, RadarBlocks.SPEC);
		registerDefaultState(defaultBlockState().setValue(LIT, false));
	}

	@Override
	protected MapCodec<RadarBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(LIT);
	}

	@Override
	protected InteractionResult useMain(GridContext context, BlockState state, BlockPos main, BlockPos clicked, Player player, BlockHitResult hit) {
		if (openConfigOnSneak(context, main, player)) {
			return InteractionResult.SUCCESS;
		}
		if (!context.isFunctional(main) || !(context.getBlockEntity(main) instanceof RadarBlockEntity radar)) {
			return super.useMain(context, state, main, clicked, player, hit);
		}
		if (player instanceof ServerPlayer one) {
			RadarMenu.open(one, context, radar);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
		return new RadarBlockEntity(pos, state);
	}
}
