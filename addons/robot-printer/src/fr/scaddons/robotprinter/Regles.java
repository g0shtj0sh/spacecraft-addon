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

    /** Batterie : tant qu'elle est chargée, les robots vont deux fois plus vite. Vide ou absente, rien ne change. */
    public static final double BATTERIE_VITESSE = 2;
    /** En MWh et en MW, comme les blocs de SpaceCraft : pleine en 6 min, vidée en 12 min de travail si rien ne la recharge. */
    public static final double BATTERIE_CAPACITE = 0.02, BATTERIE_CHARGE = 0.2, BATTERIE_DEPENSE = 0.1;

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

    /** Réparer ou recycler : distance de la station au vaisseau pour commencer, puis pour continuer, en blocs. */
    public static final double PORTEE_VAISSEAU = 48, PORTEE_TRAVAIL = 64;
    /** Au-delà, le vaisseau bouge : les robots attendent (m/s). */
    public static final double IMMOBILE = 0.5;
    /** Vaisseaux mémorisés par joueur ; au-delà, le plus ancien est oublié. */
    public static final int MEMOIRE_MAX = 64;
    /** Un vaisseau affaissé peut être relevé d'autant de blocs par un bloc remis sous lui. */
    public static final int RELEVE_MAX = 3;
    /** Un vaisseau qui bouge moins longtemps que ça ne met pas le chantier en pause. */
    public static final int GRACE = 60;
    /** Un vaisseau est reconnu à sa forme si au moins cette part de ses blocs suit le plan ; plus bas quand le joueur a choisi le plan lui-même. */
    public static final double RESSEMBLE = 0.6, RESSEMBLE_CHOISI = 0.3;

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

    /** Modules à fabriquer une fois, dans l'ordre de l'écran. */
    public static final String BATTERIE = "batterie", REPARATION = "reparation", RECYCLAGE = "recyclage";
    public static final List<String> MODULES = List.of(BATTERIE, REPARATION, RECYCLAGE);

    public static List<ComponentGroup> prixModule(String nom) {
        return switch (nom) {
            case BATTERIE -> List.of(new ComponentGroup(ModItems.STEEL_PLATE, 20), new ComponentGroup(ModItems.POWER_CELL, 6), new ComponentGroup(ModItems.COMPUTER, 4));
            case REPARATION -> List.of(new ComponentGroup(ModItems.STEEL_PLATE, 40), new ComponentGroup(ModItems.MOTOR, 8), new ComponentGroup(ModItems.COMPUTER, 12));
            case RECYCLAGE -> List.of(new ComponentGroup(ModItems.STEEL_PLATE, 40), new ComponentGroup(ModItems.MOTOR, 8), new ComponentGroup(ModItems.METAL_GRID, 8));
            default -> List.of();
        };
    }

    public static List<ComponentGroup> prixStation() {
        return List.of(new ComponentGroup(ModItems.STEEL_PLATE, 20), new ComponentGroup(ModItems.CONSTRUCTION_COMPONENT, 12),
            new ComponentGroup(ModItems.METAL_GRID, 4), new ComponentGroup(ModItems.MOTOR, 2), new ComponentGroup(ModItems.DISPLAY, 2),
            new ComponentGroup(ModItems.COMPUTER, 4));
    }
}
