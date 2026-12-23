package fr.scaddons.medical;

import com.spacecraft.content.block.multicell.MultiCellSpec;
import net.minecraft.core.Direction;

/** Tailles, cases et collisions. Façade au nord ; vu de face, SUIT se place à gauche de MEDICAL, c'est-à-dire juste après sa case x = 2. */
final class Plan {
    /** De la case principale de MEDICAL à celle de SUIT raccordé, dans le repère du modèle. */
    static final int VERS_SUIT = 2;

    /** Console (x = 0), alcôve (x = 1 et 2). Case principale au centre de l'ensemble : SuitStation mesure ses 3 blocs de portée depuis elle. */
    static final MultiCellSpec MEDICAL = MultiCellSpec.box(3, 3, 2)
        .upright()
        .main(1, 1, 0)
        .conveyorPort(1, 2, 1, Direction.UP)
        .conveyorPort(2, 2, 1, Direction.UP)
        .conveyorPort(1, 2, 0, Direction.UP)
        .conveyorPort(2, 2, 0, Direction.UP)
        // cases dont l'image change avec l'état (écrans, réservoirs, arceau) : = VISUELLES de outils/ressources.py
        .visualCells(0, 1, 0, 1, 0, 1, 1, 1, 0, 1, 1, 1, 1, 2, 0, 1, 2, 1, 2, 0, 0, 2, 0, 1, 2, 1, 0, 2, 1, 1, 2, 2, 0, 2, 2, 1)
        .allLightPassing()
        .collision(
            // socle et alcôve
            0.6, 0, 4.6, 17, 6, 31.4, 47, 0, 4.6, 48, 6, 31.4, 17, 0, 0.9, 47, 3, 30,
            15.4, 0, 0, 21.2, 6.5, 6.6, 42.8, 0, 0, 48, 6.5, 6.6,
            16.4, 6.5, 0.6, 20.6, 41, 6, 43.4, 6.5, 0.6, 47.6, 41, 6,
            17, 3, 6, 20, 41, 30, 44, 3, 6, 47.2, 41, 30.8, 20, 3, 26.4, 44, 41, 31,
            15, 40, 0.5, 48, 46, 31.4, 25, 46, 10, 39, 48, 24, 26, 37.2, 0, 38, 48, 1.8, 17, 0, 30, 47, 41, 32,
            // aile et console
            0, 0, 16, 17, 34.5, 32, 0, 32, 3.6, 17, 36.6, 31.7, 2, 36.6, 3.3, 17, 38.4, 31.8,
            6, 38.4, 6.4, 13.4, 41, 14.6, 5.8, 38.4, 18, 17, 41.7, 25.6, 0, 0, 3.6, 3.6, 32, 7.2,
            1, 6, 5.4, 16.6, 13.4, 16, 2.8, 12, 3.5, 16.7, 16, 12.4, 1, 14, 9, 16.6, 32, 16)
        .build();

    static final MultiCellSpec SUIT = MultiCellSpec.box(1, 3, 2)
        .upright()
        .main(0, 1, 0)
        .visualCells(0, 1, 0, 0, 2, 0)
        .allLightPassing()
        .collision(
            0.6, 0, 4.6, 15.4, 6, 31.4, 0, 0, 16, 16, 34.5, 32, 0, 0, 3.6, 3.6, 8.4, 7.2, 12.4, 0, 3.6, 16, 8.4, 7.2,
            0.4, 8.4, 3.9, 2.6, 32, 7, 13.4, 8.4, 3.9, 15.6, 32, 7, 0.9, 6, 6.6, 1.8, 32, 16, 14.2, 6, 6.6, 15.1, 32, 16,
            1.8, 6, 7.5, 14.2, 32, 16, 0, 32, 3.6, 16, 36.6, 31.7, 3.9, 36.6, 3.2, 12.1, 38.4, 31.8, 4.6, 38.4, 13, 11.4, 41, 22)
        .build();

    private Plan() {}
}
