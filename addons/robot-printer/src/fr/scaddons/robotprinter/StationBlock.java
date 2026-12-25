package fr.scaddons.robotprinter;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.multicell.Footprint;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import com.spacecraft.content.blockentity.VisualStateSync;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jspecify.annotations.Nullable;

/** La station : 3 de large, 2 de haut, 2 de profond, façade au nord. Pose, soudure, meulage et plans viennent des blocs multi-cases de SpaceCraft. */
public class StationBlock extends FootprintEntityBlock implements ConveyorConnectable {
    public static final MapCodec<StationBlock> CODEC = simpleCodec(StationBlock::new);
    /** « active » et « link » : noms que les plans de SpaceCraft tiennent pour passagers. Un autre nom ferait voir un conflit au projecteur. */
    public static final EnumProperty<Phase.Voyant> VOYANT = EnumProperty.create("active", Phase.Voyant.class);
    public static final EnumProperty<Phase.Coffre> COFFRE = EnumProperty.create("link", Phase.Coffre.class);
    static final MultiCellSpec PLAN = MultiCellSpec.box(3, 2, 2).upright().main(1, 0, 0)
        .visualCells(0, 0, 0, 1, 0, 0, 2, 0, 0, 0, 1, 0, 1, 1, 0, 2, 1, 0, 0, 0, 1, 1, 0, 1, 2, 0, 1, 0, 1, 1, 1, 1, 1, 2, 1, 1)
        .conveyorPort(0, 0, 1, Direction.SOUTH).conveyorPort(2, 0, 1, Direction.SOUTH)
        .allLightPassing().build();

    public StationBlock(Properties properties) {
        super(properties, PLAN);
        registerDefaultState(defaultBlockState().setValue(VOYANT, Phase.Voyant.ARRET).setValue(COFFRE, Phase.Coffre.AUCUN));
    }

    @Override
    protected MapCodec<StationBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(VOYANT, COFFRE);
    }

    @Override
    protected BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
        return new StationBlockEntity(pos, state);
    }

    /** Vers où regarde la façade ; null si la station est couchée. */
    static @Nullable Direction devant(BlockState principal) {
        var o = FootprintBlock.orientation(principal);
        return o.up() == Direction.UP ? o.rotation().apply(Direction.NORTH) : null;
    }

    static void montrer(GridContext context, BlockState principal, BlockPos pos, Phase.Voyant voyant, Phase.Coffre coffre) {
        if (principal.getValue(VOYANT) == voyant && principal.getValue(COFFRE) == coffre) return;
        Footprint cases = PLAN.footprint();
        var orientation = FootprintBlock.orientation(principal);
        for (int part = 0; part < cases.parts(); part++) {
            BlockPos p = cases.cell(pos, orientation, part);
            if (!context.isLoaded(p)) continue;
            BlockState avant = context.getBlockState(p);
            if (avant.getBlock() != principal.getBlock() || !((StationBlock) avant.getBlock()).isCell(avant, orientation, part)) continue;
            BlockState voulu = avant.setValue(VOYANT, voyant).setValue(COFFRE, coffre);
            if (voulu != avant) context.setBlockState(p, voulu, VisualStateSync.FLAGS);
        }
    }
}
