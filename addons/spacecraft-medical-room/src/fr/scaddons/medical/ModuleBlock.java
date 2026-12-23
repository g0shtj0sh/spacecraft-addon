package fr.scaddons.medical;

import com.spacecraft.content.block.multicell.Footprint;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import com.spacecraft.content.blockentity.VisualStateSync;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jspecify.annotations.Nullable;

/** Ce que MEDICAL et SUIT ont en commun : deux blocs SpaceCraft ordinaires et indépendants, qui changent de forme quand ils sont côte à côte. */
public abstract class ModuleBlock extends FootprintEntityBlock {
    /**
     * « link » et « active » (états) sont des noms que les plans de SpaceCraft tiennent pour passagers (BlueprintData.DYNAMIC) : ils ne sont ni
     * copiés ni comparés. Avec un autre nom, un projecteur verrait un conflit sur un bloc juste.
     */
    public static final EnumProperty<Raccord> RACCORD = EnumProperty.create("link", Raccord.class);

    protected ModuleBlock(Properties properties, MultiCellSpec spec) {
        super(properties, spec);
        registerDefaultState(defaultBlockState().setValue(etat(), Etat.ARRET).setValue(RACCORD, Raccord.AUCUN));
    }

    /** Appelé pendant la construction du bloc : doit rendre une constante. */
    abstract EnumProperty<Etat> etat();

    abstract Block partenaire();

    /** De la case principale de ce module à celle du partenaire raccordé, en cases, le long de la façade. */
    abstract int versPartenaire();

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(etat(), RACCORD);
    }

    BlockPos casePartenaire(BlockState principal, BlockPos pos) {
        return pos.offset(FootprintBlock.orientation(principal).rotation().apply(versPartenaire(), 0, 0));
    }

    /** L'état principal du partenaire s'il est exactement à sa place, dans le même sens ; à n'importe quelle étape de construction. */
    @Nullable BlockState partenaireEnPlace(GridContext context, BlockState principal, BlockPos pos) {
        BlockState autre = context.getBlockState(casePartenaire(principal, pos));
        return autre.getBlock() == partenaire() && ((ModuleBlock) autre.getBlock()).isMain(autre)
            && FootprintBlock.orientation(autre) == FootprintBlock.orientation(principal) ? autre : null;
    }

    /** Le raccord que ce module devrait avoir ; null si une partie du partenaire n'est pas chargée : on garde alors ce qu'on a. */
    @Nullable Raccord raccordVoulu(GridContext context, BlockState principal, BlockPos pos) {
        if (!BuildStage.isComplete(principal)) return Raccord.AUCUN;
        BlockPos autrePos = casePartenaire(principal, pos);
        if (!context.isLoaded(autrePos)) return null;
        BlockState autre = partenaireEnPlace(context, principal, pos);
        if (autre == null || !BuildStage.isComplete(autre)) return Raccord.AUCUN;
        if (principal.getValue(RACCORD) == Raccord.GAUCHE && autre.getValue(RACCORD) == Raccord.GAUCHE) return Raccord.GAUCHE;
        for (BlockPos p : FootprintBlock.cells(autre, autrePos)) if (!context.isLoaded(p)) return null;
        return Raccord.GAUCHE;
    }

    /** Écrit l'état visible dans toutes les cases chargées ; seules celles qui changent sont renvoyées aux joueurs. */
    void ecrire(GridContext context, BlockState principal, BlockPos pos, Etat etat, Raccord raccord) {
        Footprint cases = spec().footprint();
        var orientation = FootprintBlock.orientation(principal);
        for (int part = 0; part < cases.parts(); part++) {
            BlockPos p = cases.cell(pos, orientation, part);
            if (!context.isLoaded(p)) continue;
            BlockState avant = context.getBlockState(p);
            if (!isCell(avant, orientation, part)) continue;
            BlockState voulu = avant.setValue(etat(), spec().visualCell(part) ? etat : Etat.ARRET).setValue(RACCORD, raccord);
            if (voulu != avant) context.setBlockState(p, voulu, VisualStateSync.FLAGS);
        }
    }
}
