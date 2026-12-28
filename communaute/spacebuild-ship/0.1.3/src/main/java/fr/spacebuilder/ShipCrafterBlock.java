package fr.spacebuilder;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Le socle du Crafteur : deux blocs sur deux au sol. Le bras, dessiné au-dessus, ne prend pas de place. */
public final class ShipCrafterBlock extends FootprintEntityBlock {
	public static final MultiCellSpec SPEC = MultiCellSpec.box(2, 1, 2).upright().allLightPassing().build();
	public static final MapCodec<ShipCrafterBlock> CODEC = simpleCodec(ShipCrafterBlock::new);

	public ShipCrafterBlock(Properties properties) {
		super(properties, SPEC);
	}

	@Override
	protected MapCodec<ShipCrafterBlock> codec() {
		return CODEC;
	}

	@Override
	protected BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
		return new ShipCrafterBlockEntity(pos, state);
	}
}
