package fr.scaddons.robotprinter;

import com.spacecraft.access.AccessRules;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorEndpoint;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** Les inventaires reliés à la station par des tubes. La station y prend, personne ne prend chez elle : elle n'est pas un « ConveyorEndpoint ». */
final class Tubes {
    record Relie(ConveyorEndpoint bout, Container stock, SEBlockEntity bloc) {
        boolean prenable(int slot) {
            ItemStack s = stock.getItem(slot);
            return !s.isEmpty() && bout.canConveyorExtract(slot) && StationBlockEntity.depensable(s);
        }
    }

    private Tubes() {}

    /** Seulement ce qui est à des alliés du propriétaire de la station, et que « qui » pourrait ouvrir lui-même. */
    static List<Relie> relies(StationBlockEntity station, @Nullable Player qui) {
        GridContext grille = station.isRemoved() ? null : station.gridContext();
        if (qui == null || grille == null || grille.grid() == null || !station.isFunctional()) return List.of();
        ConveyorNetwork reseau = grille.grid().conveyorNetwork(station.gridPos());
        if (reseau == null) return List.of();
        List<Relie> l = new ArrayList<>();
        Set<Container> vus = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ConveyorEndpoint bout : reseau.endpoints()) {
            if (!(bout instanceof SEBlockEntity bloc) || bloc.isRemoved() || !bloc.isFunctional() || !bloc.isContentSaved()) continue;
            if (!AccessRules.ownersAllied(grille.level(), AccessRules.ownerOf(station), AccessRules.ownerNameOf(station), AccessRules.ownerOf(bloc), AccessRules.ownerNameOf(bloc))) continue;
            if (!AccessRules.mayAccess(qui, AccessRules.ownerOf(bloc), AccessRules.ownerNameOf(bloc))) continue;
            Container stock = bout.conveyorInventory();
            if (vus.add(stock)) l.add(new Relie(bout, stock, bloc));
        }
        return l;
    }

    static Lot contenu(List<Relie> relies) {
        Lot l = new Lot();
        for (Relie r : relies) for (int i = 0; i < r.stock.getContainerSize(); i++) if (r.prenable(i)) l.ajouter(r.stock.getItem(i).getItem(), r.stock.getItem(i).getCount());
        return l;
    }
}
