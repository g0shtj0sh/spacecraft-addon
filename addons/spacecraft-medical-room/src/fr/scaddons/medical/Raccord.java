package fr.scaddons.medical;

import net.minecraft.util.StringRepresentable;

/**
 * Côté par lequel un module est raccordé à l'autre, vu de face : SUIT à la gauche de MEDICAL.
 * Les mondes enregistrent le nom : une valeur « droite » pourra s'ajouter sans toucher aux blocs déjà posés.
 */
public enum Raccord implements StringRepresentable {
    AUCUN("aucun"), GAUCHE("gauche");

    private final String nom;

    Raccord(String nom) {
        this.nom = nom;
    }

    @Override
    public String getSerializedName() {
        return nom;
    }
}
