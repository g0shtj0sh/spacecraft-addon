package fr.scaddons.resizer;

import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.ArmorShapeBlock;
import com.spacecraft.content.block.armor.shape.ArmorShape;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.ship.math.AxisRotation;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Une pièce de longueur × hauteur × largeur cases, dépliée en blocs. Repère de la pièce : largeur x, hauteur y, longueur z, haut en z = 0. */
public record Piece(Forme forme, ArmorMaterial materiau, int l, int h, int w, ShapeOrientation sens) {
    public Piece {
        if (!forme.permise(l, h, w)) throw new IllegalArgumentException("taille refusée : " + forme + " " + l + " × " + h + " × " + w);
        if (forme == Forme.ESCALIER && sens.up() != Direction.UP) throw new IllegalArgumentException("escalier penché : " + sens);
    }

    /** La forme réglable de ce bloc de l'outil, ou null. */
    public static Forme forme(Block b) {
        if (b instanceof EscalierBlock) return Forme.ESCALIER;
        if (!(b instanceof ArmorShapeBlock a) || a.material() == ArmorMaterial.WINDOW) return null;
        return a.shape() == ArmorShape.SLOPE_1X1 ? Forme.PENTE : a.shape() == ArmorShape.CORNER ? Forme.COIN : null;
    }

    public static ArmorMaterial materiau(Block b) {
        return b instanceof ArmorShapeBlock a ? a.material() : ArmorMaterial.LIGHT;
    }

    /**
     * Sens de la pièce à partir de l'état que l'outil poserait pour une seule case. Une pente ou un coin a plusieurs sens égaux pour SpaceCraft
     * (la pente retournée sur sa diagonale est la même) : on garde celui dont la hauteur est la verticale de la grille.
     */
    public static ShapeOrientation sens(BlockState s) {
        ShapeOrientation mieux = null;
        for (ShapeOrientation o : ShapeOrientation.values()) {
            if (s.getBlock() instanceof EscalierBlock) {
                if (o.up() == Direction.UP && o.north() == s.getValue(EscalierBlock.MONTE)) return o;
                continue;
            }
            ArmorShape f = ((ArmorShapeBlock) s.getBlock()).shape();
            if (f.canonical(o) != f.canonical(ArmorShapeBlock.orientation(s))) continue;
            if (mieux == null || rang(o) < rang(mieux)) mieux = o;
        }
        return mieux;
    }

    private static int rang(ShapeOrientation o) {
        return o.up() == Direction.UP ? 0 : o.up() == Direction.DOWN ? 1 : 2;
    }

    /** Case (i, j, k) de la pièce, dans la grille, par rapport à sa case d'origine. */
    public BlockPos place(BlockPos origine, int i, int j, int k) {
        AxisRotation r = sens.rotation();
        return origine.offset(r.get(0, 0) * i + r.get(0, 1) * j + r.get(0, 2) * k, r.get(1, 0) * i + r.get(1, 1) * j + r.get(1, 2) * k,
            r.get(2, 0) * i + r.get(2, 1) * j + r.get(2, 2) * k);
    }

    public Map<BlockPos, BlockState> cases(BlockPos origine) {
        Map<BlockPos, BlockState> m = new LinkedHashMap<>();
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) for (int k = 0; k < l; k++) {
            BlockState s = null;
            if (forme == Forme.ESCALIER) {
                Motif motif = Motif.de(l, h, j, k);
                if (motif != null) s = ResizerMod.ESCALIER.defaultBlockState().setValue(EscalierBlock.MONTE, sens.north()).setValue(EscalierBlock.MOTIF, motif);
            } else {
                int[] p = Catalogue.plan(forme, l, h, w, i, j, k);
                if (p != null) s = Catalogue.etat(materiau, Tranche.tourner(p, sens.rotation()));
            }
            if (s != null) m.put(place(origine, i, j, k), s);
        }
        return m;
    }
}
