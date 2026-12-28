package fr.spacedeco.neon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.grid.GridContext;
import com.spacecraft.content.block.ConstructibleBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Une enseigne : un grand néon qui écrit ce qu'on veut. Un clic ouvre son écran, accroupi ouvre ses réglages de bloc. */
public final class SignBlock extends BigNeonBlock {
	public static final MapCodec<SignBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(propertiesCodec(),
		NeonShape.CODEC.fieldOf("shape").forGetter(SignBlock::shape),
		Codec.BOOL.fieldOf("spaced").forGetter(block -> block.mount() == NeonMount.SPACED))
		.apply(i, (properties, shape, spaced) -> new SignBlock(properties, shape, spaced ? NeonMount.SPACED : NeonMount.FLUSH)));

	public SignBlock(Properties properties, NeonShape shape, NeonMount mount) {
		super(properties, shape, mount);
	}

	@Override
	protected MapCodec<SignBlock> codec() {
		return CODEC;
	}

	@Override
	protected BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
		return new SignBlockEntity(pos, state);
	}

	@Override
	public boolean isInteractive(BlockState state) {
		return true;
	}

	@Override
	protected InteractionResult useMain(GridContext context, BlockState state, BlockPos pos, BlockPos clicked, Player player, BlockHitResult hit) {
		if (openConfigOnSneak(context, pos, player)) {
			return InteractionResult.SUCCESS;
		}
		if (!context.isFunctional(pos)) {
			ConstructibleBehaviour.notFunctionalMessage(context, state, pos, player);
		} else if (player instanceof ServerPlayer server && context.getBlockEntity(pos) instanceof SignBlockEntity sign) {
			SignMenu.open(server, context, sign);
		}
		return InteractionResult.SUCCESS;
	}
}
