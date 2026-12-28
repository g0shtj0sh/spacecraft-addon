package fr.spacedeco.neon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.multicell.Footprint;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import com.spacecraft.grid.GridContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** Un grand néon, sur plusieurs cases. Les cases où le tube ne passe pas restent libres. */
public class BigNeonBlock extends FootprintEntityBlock implements Neon {
	public static final MapCodec<BigNeonBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(propertiesCodec(),
		NeonShape.CODEC.fieldOf("shape").forGetter(BigNeonBlock::shape),
		Codec.BOOL.fieldOf("spaced").forGetter(block -> block.mount == NeonMount.SPACED))
		.apply(i, (properties, shape, spaced) -> new BigNeonBlock(properties, shape, spaced ? NeonMount.SPACED : NeonMount.FLUSH)));

	private final NeonShape shape;
	private final NeonMount mount;
	private final NeonOutline outline;

	public BigNeonBlock(Properties properties, NeonShape shape, NeonMount mount) {
		super(properties, spec(shape));
		this.shape = shape;
		this.mount = mount;
		this.outline = new NeonOutline(this);
	}

	private static MultiCellSpec spec(NeonShape shape) {
		MultiCellSpec.Builder builder = MultiCellSpec.box(shape.w, 1, shape.h).upright().allLightPassing();
		for (int row = 0; row < shape.h; row++) {
			for (int column = 0; column < shape.w; column++) {
				if (!shape.touches(column, row)) {
					builder.absent(column, 0, shape.h - 1 - row);
				}
			}
		}
		return builder.build();
	}

	@Override
	public NeonShape shape() {
		return shape;
	}

	@Override
	public NeonMount mount() {
		return mount;
	}

	@Override
	public int column(BlockState state) {
		return spec().footprint().x(part(state));
	}

	@Override
	public int row(BlockState state) {
		Footprint footprint = spec().footprint();
		return shape.h - 1 - footprint.z(part(state));
	}

	@Override
	protected MapCodec<? extends BigNeonBlock> codec() {
		return CODEC;
	}

	@Override
	protected boolean ticks() {
		return false;
	}

	/** Rien à retenir : la couleur est dans la peinture, la forme dans le bloc. */
	@Override
	protected @Nullable BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
		return null;
	}

	@Override
	public boolean isInteractive(BlockState state) {
		return false;
	}

	@Override
	protected InteractionResult useMain(GridContext context, BlockState state, BlockPos pos, BlockPos clicked, Player player, BlockHitResult hit) {
		return InteractionResult.PASS;
	}

	@Override
	public ShapeOrientation autoOrientation(BlockPlaceContext context) {
		return NeonBlock.placed(context);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return outline.of(state, level, pos);
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected VoxelShape getOcclusionShape(BlockState state) {
		return Shapes.empty();
	}

	@Override
	protected int getLightDampening(BlockState state) {
		return 0;
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}
}
