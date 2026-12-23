package fr.scaddons.robotprinter.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.scaddons.robotprinter.Robot;
import fr.scaddons.robotprinter.RobotPrinterMod;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

/** Les modèles dessinés par le code : pièces des robots et modules de la station. Faits par outils/ressources.py. */
final class Modeles {
    static final String[] VISAGES = {"colere", "concentre", "content", "dort", "fier", "neutre", "panne", "surpris", "triste", "vole"};
    /** Noms des améliorations à venir : le module n'apparaît que si le serveur l'annonce. */
    static final String[] MODULES = {"batterie", "reparation", "recyclage"};
    private static final RenderType FEUILLE = RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS);
    private static final int[] SANS_TEINTE = new int[0];
    private static final Map<String, ExtraModelKey<BlockStateModel>> CLES = new LinkedHashMap<>();

    static {
        for (Robot.Type t : Robot.Type.values()) {
            for (String p : new String[] {"corps", "bras", "helice"}) cle("robot/" + t.cle() + "_" + p);
            for (String v : VISAGES) cle("robot/" + t.cle() + "_visage_" + v);
        }
        for (String m : MODULES) cle("module_" + m);
    }

    private Modeles() {}

    private static void cle(String chemin) {
        CLES.put(chemin, ExtraModelKey.create(() -> RobotPrinterMod.ID + ":" + chemin));
    }

    static void enregistrer() {
        ModelLoadingPlugin.register(c -> CLES.forEach((chemin, cle) -> c.addModel(cle, SimpleUnbakedExtraModel.blockStateModel(RobotPrinterMod.id("block/" + chemin)))));
    }

    static void dessiner(String chemin, int lumiere, PoseStack pose, SubmitNodeCollector sortie) {
        BlockStateModel modele = ((FabricModelManager) Minecraft.getInstance().getModelManager()).getModel(CLES.get(chemin));
        if (modele == null) return;
        List<BlockStateModelPart> pieces = new ArrayList<>();
        modele.collectParts(RandomSource.create(42), pieces);
        sortie.submitBlockModel(pose, FEUILLE, pieces, SANS_TEINTE, lumiere, OverlayTexture.NO_OVERLAY, 0);
    }
}
