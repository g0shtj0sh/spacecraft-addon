package fr.spaceaddition.cloak;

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

/** Le générateur de camouflage : quatre griffes autour d'un cube qui se défait quand le vaisseau disparaît. */
public final class CloakBlock extends SEEntityBlock {
	public static final MapCodec<CloakBlock> CODEC = simpleCodec(CloakBlock::new);
	/** En service sur un vaisseau : le cube du modèle laisse la place à celui que le client anime. */
	public static final BooleanProperty LIT = BooleanProperty.create("lit");

	public CloakBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LIT, false));
	}

	@Override
	protected MapCodec<CloakBlock> codec() {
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
		if (!context.isFunctional(gridPos) || !(context.getBlockEntity(gridPos) instanceof CloakBlockEntity cloak)) {
			return super.useInGrid(context, state, gridPos, player, hitResult);
		}
		if (player instanceof ServerPlayer one) {
			CloakMenu.open(one, context, cloak);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new CloakBlockEntity(pos, state);
	}
}
