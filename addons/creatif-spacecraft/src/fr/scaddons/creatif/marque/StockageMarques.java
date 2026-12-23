package fr.scaddons.creatif.marque;

/** Ajouté par mixin à ShipBlockStorage (blocs d'un vaisseau, ou d'un plan) : ses marques, en coordonnées locales. */
public interface StockageMarques {
    Marques sca$marques();

    void sca$setMarques(Marques marques);
}
