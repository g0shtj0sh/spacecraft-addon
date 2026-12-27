package fr.scaddons.resizer;

import com.spacecraft.content.block.armor.shape.ShapeVoxels;
import com.spacecraft.ship.math.AxisRotation;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Ce que contient UNE case d'une grande pièce : le cube coupé par le plan {@code a·x + b·y + c·z = d} (entiers premiers entre eux), côté
 * {@code ≤ d} gardé. La tranche se suffit à elle-même : sa forme ne dépend ni de la position, ni du monde, ni des cases voisines. C'est ce qui
 * rend la hitbox juste partout où SpaceCraft lit l'état seul (vaisseaux, tirs, projections).
 *
 * <p>Le nom enregistré dans les mondes et les plans est le plan lui-même ({@code p0_1_4_4}, signe moins écrit {@code m}) : agrandir le
 * catalogue plus tard ne change le sens d'aucune sauvegarde.
 */
public final class Tranche implements Comparable<Tranche> {
    private static final int R = ShapeVoxels.RESOLUTION;
    /** Deux tranches aux mêmes voxels partagent la même forme : les caches de SpaceCraft sont tenus par identité de forme. */
    private static final Map<BitSet, VoxelShape> FORMES = new HashMap<>();

    public final int a, b, c, d;
    public final String nom;
    private volatile VoxelShape collision, occlusion;
    /** Faces entièrement pleines, un bit par direction. */
    public final int facesPleines;
    public final double volume;

    Tranche(int a, int b, int c, int d) {
        this.a = a;
        this.b = b;
        this.c = c;
        this.d = d;
        nom = nom(a, b, c, d);
        int faces = 0;
        for (Direction dir : Direction.values()) {
            int n = a * dir.getStepX() + b * dir.getStepY() + c * dir.getStepZ();
            // Plus grande valeur du plan sur la face : somme des positifs, en remplaçant l'axe de la face par sa coordonnée fixe.
            int axe = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? n : 0;
            int max = axe + (dir.getAxis() == Direction.Axis.X ? 0 : Math.max(a, 0)) + (dir.getAxis() == Direction.Axis.Y ? 0 : Math.max(b, 0))
                + (dir.getAxis() == Direction.Axis.Z ? 0 : Math.max(c, 0));
            if (max <= d) faces |= 1 << dir.get3DDataValue();
        }
        facesPleines = faces;
        volume = volume();
    }

    /** Formes calculées à la première demande : la plupart des tranches ne servent jamais dans une partie. */
    private void formes() {
        BitSet centre = new BitSet(), dedans = new BitSet();
        for (int x = 0; x < R; x++) for (int y = 0; y < R; y++) for (int z = 0; z < R; z++) {
            int milieu = a * (2 * x + 1) + b * (2 * y + 1) + c * (2 * z + 1);
            if (milieu <= 2 * R * d) centre.set(ShapeVoxels.index(x, y, z));
            if (a * x + b * y + c * z + Math.max(a, 0) + Math.max(b, 0) + Math.max(c, 0) <= R * d) dedans.set(ShapeVoxels.index(x, y, z));
        }
        synchronized (FORMES) {
            occlusion = Occlusion.de(dedans, facesPleines);
            collision = FORMES.computeIfAbsent(centre, ShapeVoxels::shape);
        }
    }

    public VoxelShape collision() {
        if (collision == null) formes();
        return collision;
    }

    /** Pour cacher la face d'un voisin : seulement nos faces entièrement pleines, jamais une face coupée. */
    public VoxelShape occlusion() {
        if (occlusion == null) formes();
        return occlusion;
    }

    /** Volume exact du cube coupé (inclusion-exclusion sur les huit sommets). */
    private double volume() {
        int[] n = {Math.abs(a), Math.abs(b), Math.abs(c)};
        double seuil = d - Math.min(a, 0) - Math.min(b, 0) - Math.min(c, 0);
        int axes = 0;
        double produit = 1, somme = 0;
        for (int v : n) if (v > 0) {
            axes++;
            produit *= v * axes;
        }
        for (int s = 0; s < 8; s++) {
            double t = seuil;
            boolean utile = true;
            for (int i = 0; i < 3; i++) if ((s >> i & 1) == 1) {
                utile &= n[i] > 0;
                t -= n[i];
            }
            if (utile && t > 0) somme += (Integer.bitCount(s) % 2 == 0 ? 1 : -1) * Math.pow(t, axes);
        }
        return somme / produit;
    }

    /** Le plan tourné autour du centre de la case. */
    static int[] tourner(int[] p, AxisRotation r) {
        int[] n = new int[4];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) n[i] += r.get(i, j) * p[j];
        n[3] = p[3] + (n[0] + n[1] + n[2] - p[0] - p[1] - p[2]) / 2;
        return n;
    }

    static String nom(int a, int b, int c, int d) {
        return ("p" + a + "_" + b + "_" + c + "_" + d).replace('-', 'm');
    }

    public int[] plan() {
        return new int[] {a, b, c, d};
    }

    @Override
    public int compareTo(Tranche o) {
        return nom.compareTo(o.nom);
    }

    @Override
    public String toString() {
        return nom;
    }

    static int formesPartagees() {
        return FORMES.size();
    }
}
