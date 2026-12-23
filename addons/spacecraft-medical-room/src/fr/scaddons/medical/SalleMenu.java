package fr.scaddons.medical;

import com.spacecraft.content.menu.MenuValues;
import com.spacecraft.content.menu.SEMenu;
import com.spacecraft.grid.gas.GasType;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import com.spacecraft.survival.SuitStation;
import com.spacecraft.survival.respawn.RespawnService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** La console. SuitStation ne soigne que les joueurs dont ce menu est ouvert. */
public class SalleMenu extends SEMenu {
    public static final int SOIN = 1, LOIN = 2, LIE = 4, ALIMENTEE = 8, SANS_PLACE = 16;
    public static final int BOUTON_REAPPARITION = 0;
    private static final int CHAMPS = 6;
    private final ContainerData mesures;
    private final @Nullable MedicalBlockEntity salle;

    public SalleMenu(int id, Inventory inventaire) {
        this(id, inventaire, new SimpleContainerData(CHAMPS), null);
    }

    SalleMenu(int id, Inventory inventaire, ContainerData mesures, @Nullable MedicalBlockEntity salle) {
        super(MedicalMod.MENU, id, inventaire, salle);
        this.mesures = mesures;
        this.salle = salle;
        addDataSlots(mesures);
    }

    @Override
    public boolean clickMenuButton(Player joueur, int bouton) {
        if (bouton != BOUTON_REAPPARITION || salle == null || !(joueur instanceof ServerPlayer j)) return false;
        j.sendSystemMessage(RespawnService.link(j, salle));
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player joueur, int case_) {
        return ItemStack.EMPTY;
    }

    public boolean a(int drapeau) {
        return (mesures.get(1) & drapeau) != 0;
    }

    public float satisfaction() {
        return mesures.get(0) / 1000F;
    }

    public int oxygene() {
        return MenuValues.join(mesures.get(2), mesures.get(3));
    }

    public int hydrogene() {
        return MenuValues.join(mesures.get(4), mesures.get(5));
    }

    /** Valeurs lues par le serveur à chaque tick pendant que le menu est ouvert. */
    record Mesures(MedicalBlockEntity salle, Player joueur) implements ContainerData {
        @Override
        public int get(int i) {
            GridContext context = salle.gridContext();
            if (context == null) return 0;
            return switch (i) {
                case 0 -> (int) Math.round(salle.satisfaction() * 1000);
                case 1 -> drapeaux(context);
                case 2 -> MenuValues.high(gaz(context, GasType.OXYGEN));
                case 3 -> MenuValues.low(gaz(context, GasType.OXYGEN));
                case 4 -> MenuValues.high(gaz(context, GasType.HYDROGEN));
                case 5 -> MenuValues.low(gaz(context, GasType.HYDROGEN));
                default -> 0;
            };
        }

        private int drapeaux(GridContext context) {
            boolean pres = SuitStation.inRange(joueur, context, salle.gridPos());
            return (pres && salle.enSoin() ? SOIN : 0) | (pres ? 0 : LOIN)
                | (joueur instanceof ServerPlayer j && RespawnService.isLinked(j, salle) ? LIE : 0)
                | (SuitStation.powered(context, salle.gridPos()) ? ALIMENTEE : 0) | (salle.respawnCell(context) == null ? SANS_PLACE : 0);
        }

        private int gaz(GridContext context, GasType type) {
            ConveyorNetwork reseau = context.grid().conveyorNetwork(salle.gridPos());
            return reseau == null ? 0 : MenuValues.clamp(reseau.gas().available(type));
        }

        @Override
        public void set(int i, int valeur) {}

        @Override
        public int getCount() {
            return CHAMPS;
        }
    }
}
