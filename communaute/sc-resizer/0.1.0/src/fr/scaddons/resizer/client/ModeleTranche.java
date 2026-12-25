package fr.scaddons.resizer.client;

import com.spacecraft.client.render.connected.PaintView;
import com.spacecraft.client.render.connected.PaintedPart;
import com.spacecraft.content.block.armor.shape.ConnectedTiles;
import com.spacecraft.content.block.armor.shape.ShapeQuads;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.paint.Paint;
import com.spacecraft.paint.PaintFinish;
import fr.scaddons.resizer.TrancheBlock;
import java.util.List;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Une tranche d'armure : faces exactes, tuiles raccordées aux voisines de même matériau et de même peinture, faces cachées retirées. */
final class ModeleTranche extends ModeleCase {
    private final BlockState etat;
    /** Null aux paliers « ossature » et « en cours », qui n'ont qu'une image. */
    private final Images.Armure armure;
    private final Images.Finitions finitions;
    private final BakedQuad.MaterialInfo simple;
    private final Material.Baked particule;
    private Geometrie geometrie;

    ModeleTranche(BlockState s, ModelBaker b) {
        etat = s;
        TrancheBlock bloc = (TrancheBlock) s.getBlock();
        BuildStage palier = BuildStage.of(s);
        boolean entiere = BuildStage.isOperational(s);
        armure = entiere ? b.compute(new Images.CleArmure(bloc.materiau, palier == BuildStage.DAMAGED)) : null;
        finitions = entiere ? b.compute(new Images.CleFinitions()) : null;
        var image = Images.sc(palier == BuildStage.FRAME ? "block/construction_frame" : "block/" + bloc.materiau.texture() + "_partial");
        simple = entiere ? null : b.compute(new Images.CleSimple(image));
        particule = entiere ? armure.particule() : b.compute(new Images.CleParticule(image));
    }

    private Geometrie geometrie() {
        if (geometrie == null) geometrie = Geometrie.de(etat);
        return geometrie;
    }

    @Override
    Material.Baked particule() {
        return particule;
    }

    @Override
    int drapeaux() {
        return entiere() ? armure.drapeaux() | finitions.drapeaux() : simple.flags();
    }

    private boolean entiere() {
        return armure != null;
    }

    @Override
    BlockStateModelPart seule() {
        Geometrie g = geometrie();
        List<BakedQuad>[] f = Piece3D.vide();
        for (int i = 0; i < g.faces.length; i++)
            poser(f, g.faces[i], entiere() ? armure.tuiles()[ConnectedTiles.index(g.masque(i, null))] : simple);
        return new Piece3D(f, particule, drapeaux());
    }

    private static void poser(List<BakedQuad>[] f, Geometrie.Face face, BakedQuad.MaterialInfo m) {
        for (double[][] q : face.quads) {
            double[][] uv = new double[4][];
            for (int i = 0; i < 4; i++) uv[i] = ShapeQuads.uv(q[i], face.sens);
            f[face.bord == null ? 6 : face.bord.ordinal()].add(Quads.quad(q, uv, face.sens, m));
        }
    }

    @Override
    BlockStateModelPart parmi(BlockAndTintGetter vue, BlockPos p, BlockState s) {
        Geometrie g = geometrie();
        if (!entiere()) return seule();
        PaintView vuePeinture = PaintView.of(vue);
        int peinture = vuePeinture == null ? Paint.NONE : vuePeinture.paint(p);
        boolean peinte = Paint.isPainted(peinture);
        PaintFinish finition = peinte ? Paint.finish(peinture) : PaintFinish.STANDARD;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        Geometrie.Voisines voisines = (dx, dy, dz) -> {
            q.set(p.getX() + dx, p.getY() + dy, p.getZ() + dz);
            BlockState v = vue.getBlockState(q);
            if (!BuildStage.isOperational(v)) return null;
            Geometrie autre = Geometrie.de(v);
            if (autre == null || (vuePeinture == null ? Paint.NONE : vuePeinture.paint(q)) != peinture) return null;
            // Une finition couvre le matériau : même peinture, même tôle, quel que soit le blindage dessous.
            return finition != PaintFinish.STANDARD || Geometrie.materiau(v) == ((TrancheBlock) s.getBlock()).materiau ? autre : null;
        };
        List<BakedQuad>[] f = null;
        for (int i = 0; i < g.faces.length; i++) {
            Geometrie.Face face = g.faces[i];
            if (face.bord != null) {
                BlockState v = vue.getBlockState(q.setWithOffset(p, face.bord));
                if (!net.minecraft.world.level.block.Block.shouldRenderFace(s, v, face.bord) || BuildStage.isOperational(v) && g.cachee(i, opaque(v))) continue;
            }
            if (f == null) f = Piece3D.vide();
            if (finition == PaintFinish.STANDARD) {
                int tuile = ConnectedTiles.index(g.masque(i, voisines));
                poser(f, face, (peinte ? armure.teintees() : armure.tuiles())[tuile]);
            } else finir(f, face, finition, finition.framed() ? g.masque(i, voisines) : -1, p);
        }
        if (f == null) return null;
        Piece3D piece = new Piece3D(f, particule, drapeaux());
        return peinte ? new PaintedPart(piece, f, drapeaux(), 0xFF000000 | Paint.rgb(peinture), false) : piece;
    }

    private static Geometrie opaque(BlockState v) {
        var m = Geometrie.materiau(v);
        return m == null || m.translucent() ? null : Geometrie.de(v);
    }

    /** Finition : une image de deux blocs de côté, avec un liseré sur les bords libres. masque = -1 : image faite pour être vue seule. */
    private void finir(List<BakedQuad>[] f, Geometrie.Face face, PaintFinish fin, int masque, BlockPos p) {
        int libre = masque < 0 ? 0 : (masque & ConnectedTiles.LEFT) == 0 ? 1 : 0;
        if (masque >= 0) libre |= ((masque & ConnectedTiles.RIGHT) == 0 ? 2 : 0) | ((masque & ConnectedTiles.TOP) == 0 ? 4 : 0) | ((masque & ConnectedTiles.BOTTOM) == 0 ? 8 : 0);
        int variante = masque < 0 ? Images.SEULE : libre;
        int demiU = switch (face.sens.getAxis()) {
            case X -> p.getZ() & 1;
            default -> p.getX() & 1;
        }, demiV = face.sens.getAxis() == Direction.Axis.Y ? p.getZ() & 1 : p.getY() & 1;
        for (BakedQuad.MaterialInfo m : new BakedQuad.MaterialInfo[] {finitions.fonds().get(fin)[variante], finitions.reflets().get(fin)[variante]}) {
            if (m == null) continue;
            for (double[][] quad : face.quads) {
                double[][] uv = new double[4][];
                for (int i = 0; i < 4; i++) {
                    double[] t = ShapeQuads.uv(quad[i], face.sens);
                    uv[i] = new double[] {moitie(t[0], demiU, (libre & 1) != 0, (libre & 2) != 0), moitie(t[1], demiV, (libre & 4) != 0, (libre & 8) != 0)};
                }
                f[face.bord == null ? 6 : face.bord.ordinal()].add(Quads.quad(quad, uv, face.sens, m));
            }
        }
    }

    /** Place dans l'image double, en s'écartant d'un demi-pixel du bord qui n'est pas libre quand l'autre l'est. */
    private static double moitie(double x, int demi, boolean basLibre, boolean hautLibre) {
        double e = .5 / 32, bas = !basLibre && hautLibre ? e : 0, haut = !hautLibre && basLibre ? 1 - e : 1;
        return (demi + bas + x * (haut - bas)) / 2;
    }
}
