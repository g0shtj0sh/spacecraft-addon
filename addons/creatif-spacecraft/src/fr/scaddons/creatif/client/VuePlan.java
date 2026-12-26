package fr.scaddons.creatif.client;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.preview.PreviewCamera;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.client.preview.BlueprintPreviewRenderState;
import com.spacecraft.client.preview.PreviewMesh;
import com.spacecraft.client.preview.PreviewMeshes;
import fr.scaddons.creatif.client.apercu.ApercuAllege;
import fr.scaddons.creatif.client.mixin.GuiGraphicsAccessor;
import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** Le cadre carré où tourne le plan choisi : lit le fichier, demande le maillage, suit la souris. */
final class VuePlan extends Zone {
    private static final int HAUT = 0xFF2A2F38;
    private static final int BAS = 0xFF151820;

    private final Font police;
    private final PreviewCamera camera = new PreviewCamera();
    private @Nullable UUID choisi;
    private @Nullable BlueprintData plan;
    /** Numéro de la dernière lecture demandée : une réponse plus ancienne est jetée. */
    private int demande;
    private boolean tenu;

    VuePlan(Font police, int cote) {
        super(cote, cote);
        this.police = police;
    }

    /** Autre plan : la vue repart de zéro. */
    void montrer(@Nullable UUID id, @Nullable Path fichier) {
        if (Objects.equals(id, choisi)) return;
        ApercuAllege.abandonner();
        choisi = id;
        plan = null;
        camera.reset();
        lire(fichier);
    }

    /** Même plan, fichier peut-être changé : l'image actuelle reste jusqu'à la nouvelle. */
    void relire(@Nullable Path fichier) {
        if (choisi != null) ApercuAllege.oublier(choisi);
        lire(fichier);
    }

    private void lire(@Nullable Path fichier) {
        int numero = ++demande;
        if (fichier == null) return;
        Util.ioPool().execute(() -> {
            BlueprintData lu;
            try {
                lu = BlueprintFiles.read(fichier).data();
            } catch (Exception illisible) {
                return;
            }
            Minecraft.getInstance().execute(() -> {
                if (numero == demande) plan = lu;
            });
        });
    }

    // Dessin

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int sourisX, int sourisY, float partiel) {
        LogicUi.well(g, getX() - 2, getY() - 2, width + 4, height + 4);
        g.fillGradient(getX(), getY(), getRight(), getBottom(), HAUT, BAS);
        if (choisi == null) return;
        String legende = plan == null ? "preview_building" : dessinerPlan(g, plan);
        if (legende != null) centrer(g, DossierPlans.mot(legende), legende.equals("preview_simplified") ? height - 11 : height / 2 - 4);
        if (isMouseOver(sourisX, sourisY)) centrer(g, DossierPlans.mot("preview_hint"), height + 4);
    }

    /** Dessine le plan s'il est prêt et rend le mot à écrire dans le cadre, ou null. */
    private @Nullable String dessinerPlan(GuiGraphicsExtractor g, BlueprintData voulu) {
        PreviewMesh image = PreviewMeshes.get(voulu);
        if (image == null) return "preview_building";
        String legende = null;
        if (image.tooDetailed()) {
            ApercuAllege.Pret allege = ApercuAllege.get(voulu);
            if (allege == null) return "preview_building";
            if (allege.mesh() == null) return "preview_too_big";
            image = allege.mesh();
            legende = "preview_simplified";
        }
        long instant = Util.getMillis();
        camera.advance(instant);
        var vue = camera.view(instant, image.quadCount());
        var etat = new BlueprintPreviewRenderState(image, vue, getX(), getY(), getRight(), getBottom(), null);
        ((GuiGraphicsAccessor) g).sca$guiRenderState().addPicturesInPictureState(etat);
        return legende;
    }

    private void centrer(GuiGraphicsExtractor g, Component mot, int y) {
        String texte = LogicUi.trim(police, mot.getString(), width);
        g.text(police, texte, getX() + (width - police.width(texte)) / 2, getY() + y, LogicUi.TEXT_DIM, false);
    }

    // Souris : on ne tourne que ce qu'on voit

    @Override
    public boolean isMouseOver(double x, double y) {
        return plan != null && super.isMouseOver(x, y);
    }

    @Override
    public void onClick(MouseButtonEvent clic, boolean deuxieme) {
        tenu = true;
        camera.press(Util.getMillis());
    }

    /** Vrai tant que la vue est tenue, même si la souris sort du cadre. */
    boolean tourner(double dx, double dy) {
        if (tenu) camera.drag(dx, dy, Util.getMillis());
        return tenu;
    }

    boolean lacher() {
        boolean avant = tenu;
        tenu = false;
        if (avant) camera.release(Util.getMillis());
        return avant;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double cote, double cran) {
        camera.scroll(cran, Util.getMillis());
        return true;
    }
}
