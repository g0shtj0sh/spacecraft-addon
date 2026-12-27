package fr.scaddons.utilities;
import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.SEBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;

/** Rail du champ de force : décor et support, sans mémoire ; c'est la commande qui lit le cadre. Droit, montant ou angle : le client le voit aux voisins. */
public class RailBlock extends SEBlock implements Lumieres.Lumineux {
    static final MapCodec<RailBlock> CODEC = simpleCodec(RailBlock::new);
    public RailBlock(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP)); }
    @Override protected MapCodec<RailBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(FACING); }
    /** Posé sur une surface, il ouvre vers l'extérieur. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace()); }
}
