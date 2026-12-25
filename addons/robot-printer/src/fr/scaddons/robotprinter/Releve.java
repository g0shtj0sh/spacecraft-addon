package fr.scaddons.robotprinter;

import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.ShipEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Ce qui sépare un vaisseau de sa référence. manquants : à reposer. abimes : là, mais incomplets. modifies : autre bloc que prévu, ajoutes : hors du
 * plan ; ni les uns ni les autres ne sont touchés. isoles : manquants que plus rien ne relie au vaisseau.
 */
record Releve(Chantier chantier, Lot besoin, int manquants, int abimes, int modifies, int ajoutes, int isoles, int marque) {
    int aFaire() {
        return manquants + abimes;
    }

    /** « reference » : tout le plan, dans le repère du vaisseau. Le chantier rendu n'a que ce qui est à faire, chaque bloc accroché à un bloc déjà là. */
    static Releve de(ShipEntity ship, GridContext bord, Chantier reference) {
        List<Chantier.Unite> abimes = new ArrayList<>(), manquants = new ArrayList<>();
        int modifies = 0;
        for (Chantier.Unite u : reference.unites) switch (StationBlockEntity.etat(bord, u)) {
            case A_SOUDER -> abimes.add(u);
            case A_POSER -> manquants.add(u);
            case CONFLIT -> modifies++;
            default -> {}
        }
        Set<Integer> attend = new HashSet<>();
        ArrayDeque<Integer> file = new ArrayDeque<>();
        Chantier trous = reference.avec(manquants);
        for (int i = 0; i < manquants.size(); i++) if (accroche(bord, manquants.get(i))) file.add(i); else attend.add(i);
        List<Chantier.Unite> aFaire = new ArrayList<>(abimes);
        while (!file.isEmpty()) {
            Chantier.Unite u = manquants.get(file.poll());
            aFaire.add(u);
            for (long c : u.cases()) for (Direction d : Direction.values()) {
                int v = trous.cases.get(BlockPos.offset(c, d));
                if (v >= 0 && attend.remove(v)) file.add(v);
            }
        }
        int[] ajoutes = new int[1];
        ship.getStorage().forEachBlock((x, y, z, s) -> { if (!MultiCellBlock.isSecondary(s) && !MultiCellBlock.isAttached(s) && reference.cases.get(BlockPos.asLong(x, y, z)) < 0) ajoutes[0]++; });
        Chantier c = reference.avec(aFaire);
        Lot besoin = StationBlockEntity.besoin(bord, c);
        int marque = 31 * besoin.compte().hashCode() + modifies;
        for (Chantier.Unite u : aFaire) marque = 31 * marque + u.pos().hashCode();
        return new Releve(c, besoin, aFaire.size() - abimes.size(), abimes.size(), modifies, ajoutes[0], attend.size(), marque);
    }

    /** Un bloc du vaisseau touche-t-il déjà cette place ? Sans cela, SpaceCraft détacherait le bloc posé. */
    static boolean accroche(GridContext bord, Chantier.Unite u) {
        for (long c : u.cases()) for (Direction d : Direction.values()) if (!bord.getBlockState(BlockPos.of(BlockPos.offset(c, d))).isAir()) return true;
        return false;
    }
}
