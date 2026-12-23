package fr.scaddons.medical;

import com.spacecraft.grid.GridContext;
import com.spacecraft.survival.SuitStation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public class SuitBlockEntity extends ModuleBlockEntity {
    public SuitBlockEntity(BlockPos pos, BlockState state) {
        super(MedicalMod.SUIT_ENTITE, pos, state);
    }

    @Override
    Etat etat(GridContext context) {
        if (!isWorking() || !SuitStation.powered(context, gridPos())) return Etat.ARRET;
        BlockState state = context.getBlockState(gridPos());
        BlockState medical = state.getBlock() instanceof SuitBlock suit ? suit.partenaireEnPlace(context, state, gridPos()) : null;
        return medical != null && medical.getValue(MedicalBlock.ETAT) == Etat.RECHARGE ? Etat.RECHARGE : Etat.REPOS;
    }
}
