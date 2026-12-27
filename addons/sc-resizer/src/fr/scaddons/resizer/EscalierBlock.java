package fr.scaddons.resizer;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.SEBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Une case d'escalier de bord, ouvert dessous. La face est le côté vers lequel il monte. */
public final class EscalierBlock extends SEBlock {
    public static final EnumProperty<Direction> MONTE = BlockStateProperties.HORIZONTAL_FACING;
    static final Property<Motif> MOTIF = new Catalogue.Noms<>("motif", Motif.class, Motif.tous(), m -> m.nom);
    private static final MapCodec<EscalierBlock> CODEC = simpleCodec(EscalierBlock::new);

    public EscalierBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(MONTE, Direction.NORTH).setValue(MOTIF, Motif.de(1, 1, 0, 0)));
    }

    @Override
    protected MapCodec<? extends SEBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(MONTE, MOTIF);
    }

    public static Motif motif(BlockState s) {
        return s.getValue(MOTIF);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(MONTE, c.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return motif(s).forme(s.getValue(MONTE));
    }

    @Override
    protected VoxelShape getInteractionShape(BlockState s, BlockGetter l, BlockPos p) {
        return Shapes.block();
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState s) {
        return Shapes.empty();
    }

    @Override
    protected boolean isPathfindable(BlockState s, PathComputationType t) {
        return false;
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        return s.setValue(MONTE, r.rotate(s.getValue(MONTE)));
    }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        return s.rotate(m.getRotation(s.getValue(MONTE)));
    }
}
