package fr.scaddons.socle.client;

import fr.scaddons.socle.Marques;

/** Ajouté par mixin aux vues de rendu des vaisseaux (SectionSnapshot, ShipBlockAndTintGetter). */
public interface PorteMarques {
    Marques sca$marques();

    void sca$setMarques(Marques m);

    /** Marque du bloc à cette position du getter (0 si aucune). */
    default int sca$marque(net.minecraft.core.BlockPos pos) {
        return 0;
    }
}
