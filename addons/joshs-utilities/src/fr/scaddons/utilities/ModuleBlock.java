package fr.scaddons.utilities;
import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.SEEntityBlock;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;

/** Une machine d'une case : façade orientée, convoyeurs seulement là où le modèle en dessine un. */
public class ModuleBlock extends SEEntityBlock implements ConveyorConnectable, Lumieres.Lumineux {
    private final BiFunction<BlockPos, BlockState, BlockEntity> entite; private final Raccord raccord; private final Map<Direction, VoxelShape> formes;
    /** Faces reliées, façade au nord : aucune, le dos, ou le dos et les deux côtés. */
    public enum Raccord { AUCUN, DOS, DOS_ET_COTES }
    private final MapCodec<ModuleBlock> codec;
    public ModuleBlock(Properties p, BiFunction<BlockPos, BlockState, BlockEntity> entite, Raccord raccord) { this(p, entite, raccord, 16); }
    /** epaisseur : pièce murale, en seizièmes depuis le dos. Le dos reste une face entière : la case ferme toujours l'air contre son mur. */
    public ModuleBlock(Properties p, BiFunction<BlockPos, BlockState, BlockEntity> entite, Raccord raccord, double epaisseur) {
        super(p); this.entite = entite; this.raccord = raccord; codec = simpleCodec(q -> new ModuleBlock(q, entite, raccord, epaisseur)); formes = epaisseur >= 16 ? null : Shapes.rotateAll(Block.box(0, 0, 16 - epaisseur, 16, 16, 16));
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }
    @Override protected MapCodec<ModuleBlock> codec() { return codec; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(FACING); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return formes == null ? Shapes.block() : formes.get(facing(s)); }
    @Override public boolean connectsConveyor(BlockState s, Direction cote) {
        Direction f = facing(s); if (raccord == Raccord.AUCUN || cote == f) return false; if (cote == f.getOpposite()) return true;
        return raccord == Raccord.DOS_ET_COTES && cote.getAxis() == (f.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
    }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return entite.apply(p, s); }
}
