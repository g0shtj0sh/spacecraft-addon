package fr.spacestorage;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.SEEntityBlock;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Le stockage central : relié aux tubes par toutes ses faces sauf l'écran, il montre tout ce que contient le réseau. */
public final class StorageBlock extends SEEntityBlock implements ConveyorConnectable {
	public static final MapCodec<StorageBlock> CODEC = simpleCodec(StorageBlock::new);
	public static final BooleanProperty LIT = BlockStateProperties.LIT;

	public StorageBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
	}

	@Override
	protected MapCodec<StorageBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FACING, LIT);
	}

	@Override
	public boolean connectsConveyor(BlockState state, Direction side) {
		return side != state.getValue(FACING);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new StorageBlockEntity(pos, state);
	}
}
