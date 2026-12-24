package fr.spacedeco.field;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.content.block.SEEntityBlock;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.LogicPermissions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Le cadre lumineux. On en fait le tour du passage ; dès que le tour est complet et alimenté, le voile s'étend.
 * Un clic allume ou coupe le champ, accroupi ouvre les réglages, comme les portes de SpaceCraft.
 */
public final class FieldFrameBlock extends SEEntityBlock {
	public static final MapCodec<FieldFrameBlock> CODEC = simpleCodec(FieldFrameBlock::new);
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
	public static final BooleanProperty LIT = BlockStateProperties.LIT;
	/** Tube relié au cadre voisin, dans l'ordre de {@link FieldPlane#sides}. */
	public static final BooleanProperty[] LINKS = {BooleanProperty.create("link_0"), BooleanProperty.create("link_1"),
		BooleanProperty.create("link_2"), BooleanProperty.create("link_3")};

	public FieldFrameBlock(Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any().setValue(AXIS, Direction.Axis.Z).setValue(LIT, false);
		for (BooleanProperty link : LINKS) {
			state = state.setValue(link, false);
		}
		registerDefaultState(state);
	}

	@Override
	protected MapCodec<FieldFrameBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(AXIS, LIT);
		builder.add(LINKS);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new FieldFrameBlockEntity(pos, state);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return super.getStateForPlacement(context).setValue(AXIS, context.getNearestLookingDirection().getAxis());
	}

	static Direction.Axis turned(Direction.Axis axis, Rotation rotation) {
		return axis == Direction.Axis.Y || rotation == Rotation.NONE || rotation == Rotation.CLOCKWISE_180 ? axis
			: axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return super.rotate(state, rotation).setValue(AXIS, turned(state.getValue(AXIS), rotation));
	}

	@Override
	public InteractionResult useInGrid(GridContext context, BlockState state, BlockPos gridPos, Player player, BlockHitResult hit) {
		if (openConfigOnSneak(context, gridPos, player)) {
			return InteractionResult.SUCCESS;
		}
		if (!context.isFunctional(gridPos)) {
			ConstructibleBehaviour.notFunctionalMessage(context, state, gridPos, player);
			return InteractionResult.SUCCESS;
		}
		// Un objet en main reste utilisable : on pose le bloc de cadre suivant contre celui-ci.
		if (!player.getMainHandItem().isEmpty()) {
			return InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer server && LogicPermissions.checkConfigure(server, context, gridPos)
			&& context.getBlockEntity(gridPos) instanceof FieldFrameBlockEntity frame) {
			frame.toggle(context, server);
		}
		return InteractionResult.SUCCESS;
	}
}
