package fr.scaddons.medical;

import net.minecraft.util.StringRepresentable;

/** Ce que montre la salle : image animée des écrans, et arceau en mouvement pendant un soin. */
public enum Etat implements StringRepresentable {
    ARRET("arret"), REPOS("repos"), SOIN("soin"), RECHARGE("recharge");

    private final String nom;

    Etat(String nom) {
        this.nom = nom;
    }

    @Override
    public String getSerializedName() {
        return nom;
    }
}
