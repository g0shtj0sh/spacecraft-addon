package fr.scaddons.robotprinter;

import com.spacecraft.core.definition.ConstructionDefinition.ComponentGroup;
import com.spacecraft.registry.ModItems;
import java.util.List;

/** Tous les chiffres réglables, à un seul endroit. */
public final class Regles {
    /** Faux = il faut au moins un robot. Vrai = la station seule travaille comme un robot, à VITESSE_SANS_ROBOT. */
    public static final boolean IMPRIME_SANS_ROBOT = false;
    public static final double VITESSE_SANS_ROBOT = 1;

    public static final int ROBOTS_MAX = 6;
    /** Vitesse de soudure d'un robot ; 1 = soudeuse à main de SpaceCraft. */
    public static final double VITESSE_ROBOT = 4;
    /** Temps de vol entre deux blocs, en ticks. */
    public static final int VOL = 4;

    public static final int COFFRES_MAX = 3;
    public static final int CASES_PAR_COFFRE = 54;

    /** Entre la façade et le vaisseau, en cases. */
    public static final int ECART = 2;
    public static final int DECALAGE_MAX = 32;
    /** Le joueur doit être à cette distance de la place du vaisseau pour lancer (comme l'impression de SpaceCraft). */
    public static final double PORTEE_JOUEUR = 32;
    /** Volume de la boîte du plan (comme l'impression de SpaceCraft). */
    public static final long VOLUME_MAX = 262144;
    public static final double PORTEE_HOLOGRAMME = 96;

    /** Plans en attente derrière le plan en cours, et leur poids total dans la sauvegarde du monde. */
    public static final int FILE_MAX = 5;
    public static final int FILE_OCTETS_MAX = 1 << 20;

    private Regles() {}

    /** Prix du robot numéro n (1 à ROBOTS_MAX). Le premier est peu cher. */
    public static List<ComponentGroup> prixRobot(int n) {
        if (n <= 1) return List.of(new ComponentGroup(ModItems.INTERIOR_PLATE, 2), new ComponentGroup(ModItems.CONSTRUCTION_COMPONENT, 2),
            new ComponentGroup(ModItems.COMPUTER, 1), new ComponentGroup(ModItems.DISPLAY, 1));
        return List.of(new ComponentGroup(ModItems.INTERIOR_PLATE, 4), new ComponentGroup(ModItems.CONSTRUCTION_COMPONENT, 4),
            new ComponentGroup(ModItems.MOTOR, n - 1), new ComponentGroup(ModItems.COMPUTER, n), new ComponentGroup(ModItems.DISPLAY, 1));
    }

    /** Prix du coffre de niveau n (1 à COFFRES_MAX). */
    public static List<ComponentGroup> prixCoffre(int n) {
        return List.of(new ComponentGroup(ModItems.INTERIOR_PLATE, 6 * n), new ComponentGroup(ModItems.CONSTRUCTION_COMPONENT, 4 * n),
            new ComponentGroup(ModItems.COMPUTER, 1));
    }

    public static List<ComponentGroup> prixStation() {
        return List.of(new ComponentGroup(ModItems.STEEL_PLATE, 20), new ComponentGroup(ModItems.CONSTRUCTION_COMPONENT, 12),
            new ComponentGroup(ModItems.METAL_GRID, 4), new ComponentGroup(ModItems.MOTOR, 2), new ComponentGroup(ModItems.DISPLAY, 2),
            new ComponentGroup(ModItems.COMPUTER, 4));
    }
}
