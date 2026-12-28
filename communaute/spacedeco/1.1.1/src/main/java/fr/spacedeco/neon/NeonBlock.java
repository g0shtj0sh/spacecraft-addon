package fr.spacedeco.neon;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.block.OrientedBlock;
import com.spacecraft.ship.math.AxisRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Un néon d'une case. Pas de mémoire ni de calcul par tick : on peut en poser des milliers. */
public final class NeonBlock extends SEBlock implements OrientedBlock, Neon {
	public static final MapCodec<NeonBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(propertiesCodec(),
		NeonShape.CODEC.fieldOf("shape").forGetter(NeonBlock::shape),
		com.mojang.serialization.Codec.BOOL.fieldOf("spaced").forGetter(block -> block.mount == NeonMount.SPACED))
		.apply(i, (properties, shape, spaced) -> new NeonBlock(properties, shape, spaced ? NeonMount.SPACED : NeonMount.FLUSH)));

	private final NeonShape shape;
	private final NeonMount mount;
	private final NeonOutline outline;

	public NeonBlock(Properties properties, NeonShape shape, NeonMount mount) {
		super(properties);
		this.shape = shape;
		this.mount = mount;
		this.outline = new NeonOutline(this);
		registerDefaultState(defaultBlockState().setValue(FootprintBlock.ORIENTATION, ShapeOrientation.NORTH_UP));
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
	protected MapCodec<NeonBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FootprintBlock.ORIENTATION);
	}

	/** Le dos contre la face cliquée ; le haut du dessin vers le haut sur un mur, devant soi au sol et au plafond. */
	static ShapeOrientation placed(BlockPlaceContext context) {
		Direction base = context.getClickedFace().getOpposite();
		return ShapeOrientation.fromBaseAndBack(base, base.getAxis() == Direction.Axis.Y ? context.getHorizontalDirection() : Direction.UP);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return oriented(defaultBlockState(), placed(context));
	}

	// ---------------------------------------------------------------- orientation

	@Override
	public ShapeOrientation orientationOf(BlockState state) {
		return FootprintBlock.orientation(state);
	}

	/** Un néon automatique a la même forme dans tous les sens : seul son mur compte. */
	@Override
	public ShapeOrientation canonicalOrientation(ShapeOrientation orientation) {
		return shape.auto() ? ShapeOrientation.fromBaseAndBack(orientation.base(), orientation.base().getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP)
			: orientation;
	}

	@Override
	public BlockState oriented(BlockState state, ShapeOrientation orientation) {
		return state.setValue(FootprintBlock.ORIENTATION, canonicalOrientation(orientation));
	}

	@Override
	public BlockState rotated(BlockState state, AxisRotation rotation) {
		return oriented(state, FootprintBlock.orientation(state).then(rotation));
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return rotated(state, ShapeOrientation.yaw(rotation));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state;
	}

	// ---------------------------------------------------------------- formes et lumière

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
