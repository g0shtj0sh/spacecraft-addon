package fr.scaddons.peinture.glass;

import fr.scaddons.socle.verre.GlassShapeBlock;
import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.WindowBlock;
import com.spacecraft.grid.construction.BuildStage;
import fr.scaddons.socle.verre.PaintColor;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * sc_painter:glass = une vitre de SpaceCraft (window_block) PEINTE. C'est NOTRE bloc : il hérite de la vitre de
 * SpaceCraft (étapes de construction, comportement) et ajoute sa propre propriété sc_painter.
 * On peint une vitre de SpaceCraft -> elle devient ce bloc ; on la « gomme » -> elle redevient window_block.
 */
public class TintedGlassBlock extends WindowBlock {
    public static final MapCodec<TintedGlassBlock> CODEC = simpleCodec(TintedGlassBlock::new);

    public TintedGlassBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PaintColor.PROPERTY, PaintColor.WHITE));
    }

    @Override
    protected MapCodec<? extends WindowBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PaintColor.PROPERTY);
    }

    /** Deux vitres de couleurs différentes : on garde la face entre elles ; vitre peinte contre vitre d'origine : aussi. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState neighbor, Direction direction) {
        if (neighbor.getBlock() instanceof WindowBlock && neighbor.getBlock() != this) return false;
        if (neighbor.is(this) && neighbor.getValue(PaintColor.PROPERTY) != state.getValue(PaintColor.PROPERTY)) return false;
        // la vitre en forme qui touche toute notre face, même couleur : pas de cloison
        if (neighbor.getBlock() instanceof GlassShapeBlock forme && BuildStage.isComplete(state) && BuildStage.isComplete(neighbor)
                && neighbor.getValue(PaintColor.PROPERTY) == state.getValue(PaintColor.PROPERTY)
                && (forme.airtightFaces(neighbor) >> direction.getOpposite().get3DDataValue() & 1) != 0) {
            return true;
        }
        return super.skipRendering(state, neighbor, direction);
    }
}
