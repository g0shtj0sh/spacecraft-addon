package fr.scaddons.resizer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.spacecraft.client.render.ship.ShipOutlineRenderer;
import com.spacecraft.ship.math.AxisRotation;
import fr.scaddons.resizer.Forme;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** La pièce entière avant la pose, dessinée avec ses vrais modèles : ce qu'on voit est ce qu'on aura. */
public final class Apercu {
    /** Mêmes teintes que l'aperçu de SpaceCraft hors réglage ; pendant le réglage, la pièce garde ses vraies couleurs. */
    private static final int LIBRE = 0x6E5AA8FF, GENE = 0x6EFF4D4D, REGLAGE = 0xF0FFFFFF, BORD_LIBRE = 0xC85AA8FF, BORD_GENE = 0xC8FF4D4D, BORD_REGLAGE = 0xFFFFB000;
    private static final float RETRAIT = .998F;
    /** Sur 15 : assez pour régler une pièce dans le noir, trop peu pour qu'elle paraisse allumée. */
    private static final int LUEUR_MINIMALE = 5;

    private record Case(BlockPos place, List<BakedQuad> faces) {}

    private static ModeTaille.Bilan de;
    private static List<Case> modele;

    private Apercu() {}

    /** Vrai si notre pièce est dessinée : l'aperçu d'un seul bloc est alors inutile. */
    public static boolean dessiner(LevelRenderContext x) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden()) return false;
        float instant = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Cible c = ModeTaille.courante(mc, instant);
        if (c == null) return false;
        int[] t = ModeTaille.taille(c.forme());
        ModeTaille.Bilan b = ModeTaille.bilan(c);
        BlockPos origine = c.origine(t);
        Vec3 oeil = x.levelState().cameraRenderState.pos;
        PoseStack p = x.poseStack();
        if (c.vaisseau() != null) {
            if (!ShipOutlineRenderer.pushBlockFrame(p, c.vaisseau(), origine, oeil, instant)) return true;
        } else {
            p.pushPose();
            p.translate(origine.getX() - oeil.x, origine.getY() - oeil.y, origine.getZ() - oeil.z);
        }
        boolean reglage = ModeTaille.fige != null, ok = ModeTaille.gene(mc, c, t).isEmpty() && ModeTaille.manque(mc.player, b) == null;
        Repere r = new Repere(c.piece(t), BlockPos.ZERO, null);
        // La pièce s'allonge depuis la case visée ; le léger retrait évite qu'elle scintille contre les blocs voisins.
        double[] e = ModeTaille.echelle(c.forme());
        Vec3 pivot = r.grille(c.retourne()[2] ? t[2] : 0, c.retourne()[1] ? t[1] : 0, c.retourne()[0] ? t[0] : 0), milieu = r.grille(t[2] / 2.0, t[1] / 2.0, t[0] / 2.0);
        AxisRotation tourne = c.sens().rotation();
        float[] s = new float[3];
        for (int g = 0; g < 3; g++) s[g] = (float) (tourne.get(g, 0) != 0 ? e[2] : tourne.get(g, 1) != 0 ? e[1] : e[0]);
        p.translate(pivot.x, pivot.y, pivot.z);
        p.scale(s[0], s[1], s[2]);
        p.translate(milieu.x - pivot.x, milieu.y - pivot.y, milieu.z - pivot.z);
        p.scale(RETRAIT, RETRAIT, RETRAIT);
        p.translate(-milieu.x, -milieu.y, -milieu.z);
        faces(x, p, modele(mc, b), ok ? reglage ? REGLAGE : LIBRE : GENE);
        if (c.forme() != Forme.ESCALIER || !reglage) aretes(x, p, r, t, c.forme(), ok ? reglage ? BORD_REGLAGE : BORD_LIBRE : BORD_GENE, mc);
        p.popPose();
        return true;
    }

    private static List<Case> modele(Minecraft mc, ModeTaille.Bilan b) {
        if (de == b) return modele;
        List<Case> r = new ArrayList<>();
        Vue vue = new Vue(b.cases());
        b.cases().forEach((q, s) -> {
            BlockStateModel m = mc.getModelManager().getBlockStateModelSet().get(s);
            MutableMesh maille = Renderer.get().mutableMesh();
            ((FabricBlockStateModel) m).emitQuads(maille.emitter(), vue, q, s, RandomSource.create(42), d -> d != null && !Block.shouldRenderFace(s, vue.getBlockState(q.relative(d)), d));
            List<BakedQuad> faces = new ArrayList<>();
            maille.forEach(f -> faces.add(f.toBakedQuad(m.particleMaterial().sprite())));
            r.add(new Case(q, faces));
        });
        de = b;
        return modele = r;
    }

    /** Les modèles changent (pack de ressources) : l'aperçu gardé ne vaut plus rien. */
    static void oublier() {
        de = null;
    }

    private static void faces(LevelRenderContext x, PoseStack p, List<Case> cases, int couleur) {
        QuadInstance teinte = new QuadInstance();
        teinte.setColor(couleur);
        if (Ombres.actives()) teinte.setLightCoords(lumiere(x.levelState().cameraRenderState.pos));
        for (Case c : cases) {
            p.pushPose();
            p.translate(c.place.getX(), c.place.getY(), c.place.getZ());
            x.submitNodeCollector().submitCustomGeometry(p, RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS), (pose, sortie) -> {
                for (BakedQuad f : c.faces) sortie.putBakedQuad(pose, f, teinte);
            });
            p.popPose();
        }
    }

    /** Un shader prend la pleine lumière, valeur par défaut, pour une lampe : la pièce devient blanche. Elle reçoit donc la lumière du joueur, jamais noire. */
    private static int lumiere(Vec3 oeil) {
        int ici = LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, BlockPos.containing(oeil));
        return LightCoordsUtil.withBlock(ici, Math.max(LUEUR_MINIMALE, LightCoordsUtil.block(ici)));
    }

    private static void aretes(LevelRenderContext x, PoseStack p, Repere r, int[] t, Forme forme, int couleur, Minecraft mc) {
        float epais = mc.gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
        List<Vec3[]> traits = new ArrayList<>();
        for (double[][] f : Repere.faces(forme, t[0], t[1], t[2])) for (int i = 0; i < f.length; i++) {
            double[] a = f[i], b = f[(i + 1) % f.length];
            traits.add(new Vec3[] {r.grille(a[0], a[1], a[2]), r.grille(b[0], b[1], b[2])});
        }
        x.submitNodeCollector().submitCustomGeometry(p, RenderTypes.lines(), (pose, sortie) -> {
            for (Vec3[] v : traits) {
                Vector3f n = v[1].subtract(v[0]).toVector3f().normalize();
                for (Vec3 q : v) sortie.addVertex(pose, (float) q.x, (float) q.y, (float) q.z).setColor(couleur).setNormal(pose, n).setLineWidth(epais);
            }
        });
    }

    /** La pièce seule au monde : ses cases se raccordent entre elles. */
    private record Vue(Map<BlockPos, BlockState> cases) implements BlockAndTintGetter {
        @Override
        public BlockState getBlockState(BlockPos p) {
            return cases.getOrDefault(p, Blocks.AIR.defaultBlockState());
        }

        @Override
        public FluidState getFluidState(BlockPos p) {
            return getBlockState(p).getFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos p) {
            return null;
        }

        @Override
        public CardinalLighting cardinalLighting() {
            return EMPTY.cardinalLighting();
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return EMPTY.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos p, ColorResolver c) {
            return -1;
        }

        @Override
        public int getHeight() {
            return 64;
        }

        @Override
        public int getMinY() {
            return -32;
        }
    }
}
