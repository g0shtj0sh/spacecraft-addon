package fr.scaddons.medical.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.scaddons.medical.MedicalBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Salle posée au sol. Hors soin : une comparaison d'état par image, rien de dessiné. */
final class ArceauRenderer implements BlockEntityRenderer<MedicalBlockEntity, ArceauRenderer.Vue> {
    static final class Vue extends BlockEntityRenderState {
        boolean visible;
        float descente;
        BlockState bloc;
    }

    @Override
    public Vue createRenderState() {
        return new Vue();
    }

    @Override
    public boolean shouldRender(MedicalBlockEntity salle, Vec3 camera) {
        return Arceau.visible(salle.getBlockState()) && BlockEntityRenderer.super.shouldRender(salle, camera);
    }

    @Override
    public void extractRenderState(MedicalBlockEntity salle, Vue vue, float partiel, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay fissures) {
        BlockEntityRenderer.super.extractRenderState(salle, vue, partiel, camera, fissures);
        vue.visible = Arceau.visible(salle.getBlockState());
        vue.bloc = salle.getBlockState();
        if (vue.visible) vue.descente = Arceau.descente(partiel);
    }

    @Override
    public void submit(Vue vue, PoseStack pose, SubmitNodeCollector sortie, CameraRenderState camera) {
        if (vue.visible) Arceau.dessiner(vue.bloc, vue.descente, vue.lightCoords, pose, sortie);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
