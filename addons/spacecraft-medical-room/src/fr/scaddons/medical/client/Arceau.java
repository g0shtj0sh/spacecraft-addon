package fr.scaddons.medical.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.client.render.ship.FlameRenderType;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.ship.math.AxisRotation;
import fr.scaddons.medical.Etat;
import fr.scaddons.medical.MedicalMod;
import fr.scaddons.medical.MedicalBlock;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricModelManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.SimpleUnbakedExtraModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/**
 * L'arceau de soin, seule pièce mobile. Rangé, il fait partie du modèle du bloc (aucun coût) ; pendant un soin, le modèle le retire
 * et il est dessiné ici, au sol (ArceauRenderer) comme sur un vaisseau (ArceauVaisseau).
 */
final class Arceau {
    /** Images de l'animation « soin » : 32 images de 2 ticks, course de 28 pixels (modele-v2/animations.py). */
    private static final int TICKS = 64;
    private static final float COURSE = 28 / 16F;
    private static final RenderType FEUILLE = RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS);
    private static final ExtraModelKey<BlockStateModel> CLE = ExtraModelKey.create(() -> "sc_medical:arceau");
    private static final int[] SANS_TEINTE = new int[0];
    private static final int VOILE = 0x3C78FAEB;

    private Arceau() {}

    static void enregistrer() {
        ModelLoadingPlugin.register(c -> c.addModel(CLE, SimpleUnbakedExtraModel.blockStateModel(MedicalMod.id("block/medical_arceau"))));
    }

    static boolean visible(BlockState state) {
        return state.getBlock() instanceof MedicalBlock && state.getValue(MedicalBlock.ETAT) == Etat.SOIN && BuildStage.isOperational(state);
    }

    /** Descente en blocs, calée sur l'image animée des rails (même horloge que l'atlas des blocs). */
    static float descente(float partiel) {
        double t = (HorlogeAtlas.ticks() + partiel) % TICKS / TICKS;
        return (float) (COURSE * (0.5 - 0.5 * Math.cos(2 * Math.PI * t)));
    }

    /** Repère d'entrée : coin de la case principale. */
    static void dessiner(BlockState state, float descente, int lumiere, PoseStack pose, SubmitNodeCollector sortie) {
        BlockStateModel modele = ((FabricModelManager) Minecraft.getInstance().getModelManager()).getModel(CLE);
        if (modele == null) return;
        List<BlockStateModelPart> pieces = new ArrayList<>();
        modele.collectParts(RandomSource.create(42), pieces);
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(matrice(FootprintBlock.orientation(state).rotation()));
        // modèle écrit dans la case (1, 2, 0), au-dessus de la case principale (1, 1, 0)
        pose.translate(-0.5F, 0.5F - descente, -0.5F);
        sortie.submitBlockModel(pose, FEUILLE, pieces, SANS_TEINTE, lumiere, OverlayTexture.NO_OVERLAY, 0);
        sortie.order(1).submitCustomGeometry(pose, FlameRenderType.TYPE, (p, tampon) -> {
            float x0 = 7.3F / 16, x1 = 24.7F / 16, y = 5.7F / 16, z0 = 7F / 16, z1 = 23.8F / 16;
            float[][] coins = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z0}, {x1, z1}, {x0, z1}};
            for (int sens = 0; sens < 2; sens++) {
                for (int i = 0; i < 6; i++) {
                    float[] c = coins[sens == 0 ? i : 5 - i];
                    tampon.addVertex(p, c[0], y, c[1]).setColor(VOILE);
                }
            }
        });
        pose.popPose();
    }

    private static Matrix4f matrice(AxisRotation r) {
        Matrix4f m = new Matrix4f();
        for (int ligne = 0; ligne < 3; ligne++) for (int col = 0; col < 3; col++) m.set(col, ligne, r.get(ligne, col));
        return m;
    }
}
