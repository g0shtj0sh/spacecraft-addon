package fr.spacedeco.field;

import com.mojang.serialization.MapCodec;
import com.spacecraft.pressure.AirtightBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Le voile : étanche à l'air et à l'eau, mais tout le monde passe au travers. */
public final class FieldVeilBlock extends Block implements AirtightBlock, LiquidBlockContainer {
	public static final MapCodec<FieldVeilBlock> CODEC = simpleCodec(FieldVeilBlock::new);
	/** Normale du voile. */
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;

	public FieldVeilBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Z));
	}

	@Override
	protected MapCodec<FieldVeilBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AXIS);
	}

	@Override
	public int airtightFaces(BlockState state) {
		return ALL_FACES;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(AXIS, FieldFrameBlock.turned(state.getValue(AXIS), rotation));
	}

	@Override
	public boolean canPlaceLiquid(LivingEntity user, BlockGetter level, BlockPos pos, BlockState state, Fluid type) {
		return false;
	}

	@Override
	public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
		return false;
	}

	/** Un voisin a changé : on vérifie un peu plus tard qu'un cadre tient encore ce voile. */
	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side,
		BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
		if (side.getAxis() != state.getValue(AXIS) && !FieldPlane.holds(neighbour, state.getValue(AXIS))) {
			ticks.scheduleTick(pos, this, 60);
		}
		return super.updateShape(state, level, ticks, pos, side, neighbourPos, neighbour, random);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		for (Direction side : FieldPlane.sides(state.getValue(AXIS))) {
			BlockPos next = pos.relative(side);
			if (level.isLoaded(next) && !FieldPlane.holds(level.getBlockState(next), state.getValue(AXIS))) {
				level.removeBlock(pos, false);
				return;
			}
		}
	}
}
