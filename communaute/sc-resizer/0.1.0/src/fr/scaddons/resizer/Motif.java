package fr.scaddons.resizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Ce que contient une case d'escalier : le même escalier sans fin, coupé par la case. La ligne {@code l·y + h·z = d} passe par le fond de chaque
 * marche. Repère : haut de l'escalier au nord (z = 0).
 */
public final class Motif implements Comparable<Motif> {
    /** Épaisseur sous le bas d'une marche : la limon y tient en entier. */
    public static final double DESSOUS = .45;
    private static final Map<String, Motif> PAR_NOM = new TreeMap<>();
    private static final List<Motif> TOUS;

    /** Une marche dans la case : fond et nez (z), dessus (y) ; peut dépasser de la case, le dessin et la forme la coupent. */
    public record Marche(double z0, double z1, double y) {}

    public final int l, h, d;
    /** Hauteur d'une marche, la même pour tous les escaliers. */
    public static final double HAUT = .25;
    /** Profondeur d'une marche. */
    public final double pas;
    public final String nom;
    public final List<Marche> marches;
    private final VoxelShape[] formes = new VoxelShape[4];

    static {
        for (int l = 1; l <= 8; l++) for (int h = 1; h <= 6; h++) if (Forme.ESCALIER.permise(l, h, 1))
            for (int j = 0; j < h; j++) for (int k = 0; k < l; k++) {
                Motif m = new Motif(l, h, j, k);
                if (!m.marches.isEmpty()) PAR_NOM.putIfAbsent(m.nom, m);
            }
        TOUS = List.copyOf(PAR_NOM.values());
    }

    private Motif(int longueur, int hauteur, int j, int k) {
        int g = pgcd(longueur, hauteur);
        l = longueur / g;
        h = hauteur / g;
        d = (longueur * hauteur - longueur * j - hauteur * k) / g;
        pas = HAUT * l / h;
        nom = ("e" + l + "_" + h + "_" + d).replace('-', 'm');
        List<Marche> m = new ArrayList<>();
        for (int i = (int) Math.round(3 / HAUT); i * HAUT > 0; i--) {
            double y = i * HAUT, z0 = (d - l * y) / h, z1 = z0 + pas;
            if (Math.min(z1, 1) - Math.max(z0, 0) > 1e-6 && Math.min(y, 1) - Math.max(y - HAUT - DESSOUS, 0) > 1e-6) m.add(new Marche(z0, z1, y));
        }
        marches = List.copyOf(m);
    }

    private static int pgcd(int a, int b) {
        return b == 0 ? a : pgcd(b, a % b);
    }

    /** Motif de la case (j en hauteur, k en longueur) ; null si la case est vide. */
    static Motif de(int longueur, int hauteur, int j, int k) {
        int g = pgcd(longueur, hauteur);
        return PAR_NOM.get(("e" + longueur / g + "_" + hauteur / g + "_" + (longueur * hauteur - longueur * j - hauteur * k) / g).replace('-', 'm'));
    }

    public static List<Motif> tous() {
        return TOUS;
    }

    /** Boîtes exactes des marches, tournées vers le côté qui monte. */
    synchronized VoxelShape forme(Direction monte) {
        int i = monte.get2DDataValue();
        if (formes[i] == null) {
            VoxelShape s = Shapes.empty();
            for (Marche m : marches) {
                double z0 = Math.max(0, m.z0), z1 = Math.min(1, m.z1), y0 = Math.max(0, m.y - HAUT - DESSOUS), y1 = Math.min(1, m.y);
                s = Shapes.or(s, switch (monte) {
                    case SOUTH -> Shapes.box(0, y0, 1 - z1, 1, y1, 1 - z0);
                    case WEST -> Shapes.box(z0, y0, 0, z1, y1, 1);
                    case EAST -> Shapes.box(1 - z1, y0, 0, 1 - z0, y1, 1);
                    default -> Shapes.box(0, y0, z0, 1, y1, z1);
                });
            }
            formes[i] = s;
        }
        return formes[i];
    }

    @Override
    public int compareTo(Motif o) {
        return nom.compareTo(o.nom);
    }

    @Override
    public String toString() {
        return nom;
    }
}
