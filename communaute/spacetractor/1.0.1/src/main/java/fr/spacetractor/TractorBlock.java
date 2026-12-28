package fr.spacetractor;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.SEEntityBlock;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Le rayon tracteur : il tire devant lui, et se relie aux tubes par ses cinq autres faces. */
public final class TractorBlock extends SEEntityBlock implements ConveyorConnectable {
	public enum Beam implements StringRepresentable {
		OFF("off"), IDLE("idle"), ACTIVE("active");

		private final String name;

		Beam(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	public static final MapCodec<TractorBlock> CODEC = simpleCodec(TractorBlock::new);
	public static final EnumProperty<Beam> BEAM = EnumProperty.create("beam", Beam.class);
	/** Violet quand il attire, bleu quand il repousse. */
	public static final BooleanProperty PUSH = BooleanProperty.create("push");

	public TractorBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BEAM, Beam.OFF).setValue(PUSH, false));
	}

	@Override
	protected MapCodec<TractorBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FACING, BEAM, PUSH);
	}

	@Override
	public boolean connectsConveyor(BlockState state, Direction side) {
		return side != state.getValue(FACING);
	}

	/** Le clic droit ouvre l'écran du rayon, même avec un objet en main. */
	@Override
	public InteractionResult useInGrid(GridContext context, BlockState state, BlockPos gridPos, Player player, BlockHitResult hitResult) {
		if (openConfigOnSneak(context, gridPos, player)) {
			return InteractionResult.SUCCESS;
		}
		// À main vide, SpaceCraft ouvrirait son panneau standard : celui du rayon passe avant.
		if (!context.isFunctional(gridPos) || !(context.getBlockEntity(gridPos) instanceof TractorBlockEntity beam)) {
			return super.useInGrid(context, state, gridPos, player, hitResult);
		}
		if (player instanceof ServerPlayer one) {
			TractorMenu.open(one, context, beam);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new TractorBlockEntity(pos, state);
	}
}
