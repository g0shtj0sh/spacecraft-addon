package fr.scaddons.resizer;

import com.spacecraft.content.block.armor.shape.ShapeVoxels;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import java.util.BitSet;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Forme d'occlusion : l'intérieur en marches de 1/8 pour la lumière, mais une face ne cache son voisin que si elle est entière. */
final class Occlusion extends VoxelShape {
    private static final int R = ShapeVoxels.RESOLUTION;
    private static final DoubleList GRILLE = new DoubleArrayList(new double[] {0, .125, .25, .375, .5, .625, .75, .875, 1});
    private final int pleines;

    private Occlusion(BitSetDiscreteVoxelShape cases, int pleines) {
        super(cases);
        this.pleines = pleines;
    }

    static VoxelShape de(BitSet cases, int pleines) {
        if (cases.isEmpty()) return Shapes.empty();
        BitSetDiscreteVoxelShape s = new BitSetDiscreteVoxelShape(R, R, R);
        for (int i = cases.nextSetBit(0); i >= 0; i = cases.nextSetBit(i + 1)) s.fill(i / (R * R), i / R % R, i % R);
        return new Occlusion(s, pleines);
    }

    @Override
    public DoubleList getCoords(Direction.Axis axe) {
        return GRILLE;
    }

    @Override
    public VoxelShape getFaceShape(Direction face) {
        return (pleines & 1 << face.get3DDataValue()) != 0 ? Shapes.block() : Shapes.empty();
    }
}
