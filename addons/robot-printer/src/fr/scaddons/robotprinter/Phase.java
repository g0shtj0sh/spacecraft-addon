package fr.scaddons.robotprinter;

import java.util.Locale;

/** Où en est la station. */
public enum Phase {
    VIDE(Voyant.PRET), PRET(Voyant.PRET), REFUS(Voyant.PROBLEME), IMPRESSION(Voyant.IMPRESSION), BLOQUE(Voyant.PROBLEME), MANQUE(Voyant.PROBLEME),
    ATTENTE(Voyant.PROBLEME), ASSEMBLAGE_REFUSE(Voyant.PROBLEME), FINI(Voyant.PRET),
    /** Le plan suivant de la file attend : place libre, matériaux dans la station, ou joueur connecté. */
    SUITE(Voyant.PRET);

    public final Voyant voyant;

    Phase(Voyant voyant) {
        this.voyant = voyant;
    }

    public String cle() {
        return "gui.sc_robot_printer.phase." + name().toLowerCase(Locale.ROOT);
    }

    public enum Voyant implements net.minecraft.util.StringRepresentable {
        ARRET, PRET, IMPRESSION, PROBLEME;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Coffre implements net.minecraft.util.StringRepresentable {
        AUCUN, COFFRE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
