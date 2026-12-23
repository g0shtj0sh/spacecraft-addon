package fr.scaddons.medical;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tient à jour l'état visible et le raccord d'un module.
 * Le raccord se fait au tick qui suit la fin de la soudure. La séparation est immédiate : le module qui disparaît ou s'abîme referme son
 * partenaire dans le même appel, donc les joueurs reçoivent les deux changements ensemble et ne voient jamais un flanc ouvert.
 */
public abstract class ModuleBlockEntity extends SEBlockEntity {
    private static final int PERIODE = 10;

    protected ModuleBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected final long heure() {
        return level == null ? 0 : level.getGameTime();
    }

    abstract Etat etat(GridContext context);

    @Override
    public void serverTick(GridContext context) {
        BlockState state = context.getBlockState(gridPos());
        if (!(state.getBlock() instanceof ModuleBlock module) || !module.isMain(state)) return;
        Raccord voulu = module.raccordVoulu(context, state, gridPos());
        if (voulu != null && voulu != state.getValue(ModuleBlock.RACCORD)) {
            montrer(context, voulu);
            if (voulu != Raccord.AUCUN && context.getBlockEntity(module.casePartenaire(state, gridPos())) instanceof ModuleBlockEntity autre) autre.montrer(context, voulu);
        } else if ((heure() + (gridPos().asLong() & 7)) % PERIODE == 0) {
            Etat avant = state.getValue(module.etat());
            montrer(context, state.getValue(ModuleBlock.RACCORD));
            // les jauges de SUIT suivent la recharge en cours chez MEDICAL
            if (state.getValue(ModuleBlock.RACCORD) != Raccord.AUCUN && context.getBlockState(gridPos()).getValue(module.etat()) != avant
                && context.getBlockEntity(module.casePartenaire(state, gridPos())) instanceof SuitBlockEntity suit) suit.montrer(context, Raccord.GAUCHE);
        }
    }

    final void montrer(GridContext context, Raccord raccord) {
        BlockState state = context.getBlockState(gridPos());
        if (state.getBlock() instanceof ModuleBlock module && module.isMain(state)) module.ecrire(context, state, gridPos(), etat(context), raccord);
    }

    /** Remet le partenaire dans sa forme seule, sans toucher à son état ni à ses données. */
    private void refermerPartenaire(BlockState ancien) {
        if (!(level instanceof ServerLevel monde) || !(ancien.getBlock() instanceof ModuleBlock module) || ancien.getValue(ModuleBlock.RACCORD) == Raccord.AUCUN) return;
        GridContext context = gridContext();
        if (context == null) context = StaticGridManager.get(monde).contextAt(gridPos());      // tout juste posé : sa grille n'est pas encore construite
        BlockPos pos = module.casePartenaire(ancien, gridPos());
        if (!context.isLoaded(pos)) return;
        BlockState autre = module.partenaireEnPlace(context, ancien, gridPos());
        if (autre != null) ((ModuleBlock) autre.getBlock()).ecrire(context, autre, pos, autre.getValue(((ModuleBlock) autre.getBlock()).etat()), Raccord.AUCUN);
    }

    @Override
    public void onBlockRemoved() {
        refermerPartenaire(getBlockState());
        super.onBlockRemoved();
    }

    @Override
    public void setBlockState(BlockState state) {
        BlockState ancien = getBlockState();
        super.setBlockState(state);
        if (BuildStage.isComplete(ancien) && !BuildStage.isComplete(state)) refermerPartenaire(ancien);
    }
}
