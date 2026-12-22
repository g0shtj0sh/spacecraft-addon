package fr.scaddons.peinture.glass;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.ArmorShapeBlock;
import com.spacecraft.content.block.armor.shape.ArmorShape;
import com.spacecraft.grid.construction.BuildStage;
import fr.scaddons.peinture.PaintColor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Vitre en forme d'armure (pente, coin, demi-bloc…). On HÉRITE du bloc de forme de SpaceCraft
 * (géométrie, rotations, collisions, étanchéité, plans, vaisseaux) sans copier son code ;
 * on change seulement ce qui fait « verre » : pas d'occlusion, lumière qui passe, faces gardées entre couleurs.
 * Matériau LIGHT pour les règles internes ; la masse est estimée par SpaceCraft d'après le son « verre ».
 */
public class GlassShapeBlock extends ArmorShapeBlock {
    public static final MapCodec<GlassShapeBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ArmorShape.CODEC.fieldOf("shape").forGetter(ArmorShapeBlock::shape),
            propertiesCodec())
        .apply(i, GlassShapeBlock::new));

    public GlassShapeBlock(ArmorShape shape, Properties properties) {
        super(shape, ArmorMaterial.LIGHT, properties);
    }

    /** Notre propre propriété de couleur (sur NOTRE bloc ; avant la 0.4.0 elle venait d'un mixin sur l'armure de SpaceCraft). */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PaintColor.PROPERTY);
    }

    @Override
    protected MapCodec<? extends ArmorShapeBlock> codec() {
        return CODEC;
    }

    /** Rien n'est caché derrière une vitre. */
    @Override
    protected VoxelShape getOcclusionShape(BlockState state) {
        return Shapes.empty();
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return false;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    /** Entre deux vitres : face cachée si même couleur (règle des profils de SpaceCraft), gardée si couleurs différentes. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
        if (adjacent.getBlock() instanceof GlassShapeBlock && state.hasProperty(PaintColor.PROPERTY) && adjacent.hasProperty(PaintColor.PROPERTY)
                && state.getValue(PaintColor.PROPERTY) != adjacent.getValue(PaintColor.PROPERTY)) {
            return false;
        }
        // contre une vitre pleine de la même couleur : pas de cloison à l'intérieur de la baie
        if (adjacent.getBlock() instanceof TintedGlassBlock && BuildStage.isComplete(state) && BuildStage.isComplete(adjacent)
                && state.getValue(PaintColor.PROPERTY) == adjacent.getValue(PaintColor.PROPERTY)) {
            return true;
        }
        return super.skipRendering(state, adjacent, direction);
    }
}
