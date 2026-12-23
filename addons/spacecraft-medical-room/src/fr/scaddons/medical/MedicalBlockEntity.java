package fr.scaddons.medical;

import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.menu.SEMenu;
import com.spacecraft.core.definition.BlockDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.SuppliedPower;
import com.spacecraft.survival.SuitStation;
import com.spacecraft.survival.respawn.RespawnPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Soin, recharges et réapparition : mêmes règles et mêmes valeurs que la Medical Room de SpaceCraft (SuitStation, RespawnPoint). */
public class MedicalBlockEntity extends ModuleBlockEntity implements PowerConsumer, MenuProvider, RespawnPoint {
    private final SuitStation poste = new SuitStation(BlockDefinitions.MEDICAL_ROOM);
    private final SuppliedPower courant = new SuppliedPower();

    public MedicalBlockEntity(BlockPos pos, BlockState state) {
        super(MedicalMod.MEDICAL_ENTITE, pos, state);
    }

    @Override
    public void serverTick(GridContext context) {
        if (isWorking()) poste.tick(context, this, courant.get(context.level().getGameTime()));
        super.serverTick(context);
    }

    @Override
    Etat etat(GridContext context) {
        if (!isWorking() || !SuitStation.powered(context, gridPos())) return Etat.ARRET;
        if (!enSoin()) return Etat.REPOS;
        for (Player p : context.level().players()) {
            if (p.containerMenu instanceof SEMenu m && m.blockEntity() == this && p.getHealth() < p.getMaxHealth()) return Etat.SOIN;
        }
        return Etat.RECHARGE;
    }

    public boolean enSoin() {
        return level != null && poste.treating(heure());
    }

    public double satisfaction() {
        return level == null ? 0 : courant.get(heure());
    }

    @Override
    public PowerPriority priority() {
        return PowerPriority.LIFE_SUPPORT;
    }

    @Override
    public double demand() {
        return level != null && isWorking() ? poste.demand(heure()) : 0;
    }

    @Override
    public void onPowerSupplied(double satisfaction) {
        if (level != null) courant.set(demand() > 0 ? satisfaction : 0, heure());
    }

    // ---------- réapparition : devant l'alcôve, large de 2 cases ----------
    @Override
    public @Nullable BlockPos respawnCell(GridContext context) {
        BlockState state = context.getBlockState(gridPos());
        if (!(state.getBlock() instanceof MedicalBlock) || FootprintBlock.up(state) != Direction.UP) return null;
        for (int dx = 0; dx <= 1; dx++) {      // devant la case (1, 0) puis (2, 0) de l'alcôve, au niveau du sol de la salle
            BlockPos cell = gridPos().offset(FootprintBlock.orientation(state).rotation().apply(dx, -1, -1));
            if (libre(context, cell) && libre(context, cell.above())) return cell.immutable();
        }
        return null;
    }

    private static boolean libre(GridContext context, BlockPos pos) {
        BlockState state = context.getBlockState(pos);
        return state.getBlock().isPossibleToRespawnInThis(state);
    }

    @Override
    public boolean respawnAvailable(GridContext context) {
        return SuitStation.powered(context, gridPos());
    }

    @Override
    public float respawnYaw() {
        return SuitStation.facingYaw(getBlockState());
    }

    // ---------- console ----------
    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventaire, Player joueur) {
        return new SalleMenu(id, inventaire, new SalleMenu.Mesures(this, joueur), this);
    }
}
