package fr.scaddons.robotprinter.client;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.preview.PreviewCamera;
import com.spacecraft.client.preview.BlueprintPreviewRenderState;
import com.spacecraft.client.preview.PreviewMesh;
import com.spacecraft.client.preview.PreviewMeshes;
import com.spacecraft.client.projection.ClientBlueprintLibrary;
import com.spacecraft.client.projection.ClientProjections;
import fr.scaddons.robotprinter.client.mixin.GuiAccess;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import fr.scaddons.robotprinter.Chantier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Vec3i;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** Les plans montrés en 3D dans l'interface, par l'aperçu de SpaceCraft lui-même. */
final class Apercus {
    private static final int GARDES = 4;
    /** Fichiers de la bibliothèque déjà lus ; vide = illisible. */
    private static final Map<UUID, Optional<BlueprintData>> LUS = new LinkedHashMap<>(8, 0.75F, true);
    private static @Nullable UUID lecture;
    private static @Nullable BlueprintData dernier;

    private Apercus() {}

    static void oublier() {
        LUS.clear();
        dernier = null;
        lecture = null;
    }

    /** Plan d'un fichier de la bibliothèque : null tant qu'il se lit, vide s'il est illisible. */
    static @Nullable Optional<BlueprintData> fichier(Minecraft mc, UUID id) {
        Optional<BlueprintData> lu = LUS.get(id);
        if (lu != null || lecture != null) return lu;
        Path f = ClientBlueprintLibrary.library(mc).file(id).orElse(null);
        if (f == null) return Optional.empty();
        lecture = id;
        CompletableFuture.supplyAsync(() -> {
            try {
                return Optional.of(BlueprintFiles.read(f).data());
            } catch (IOException | RuntimeException e) {
                return Optional.<BlueprintData>empty();
            }
        }, Util.ioPool()).whenCompleteAsync((plan, erreur) -> {
            if (!id.equals(lecture)) return;
            lecture = null;
            LUS.put(id, plan == null ? Optional.empty() : plan);
            while (LUS.size() > GARDES) LUS.remove(LUS.keySet().iterator().next());
        }, mc);
        return null;
    }

    /** Le plan posé dans la station : celui de son hologramme. */
    static @Nullable BlueprintData projete(UUID id) {
        for (ClientProjections.Projection p : ClientProjections.all()) if (p.plan() != null && p.plan().id().equals(id)) return p.plan();
        return null;
    }

    /** Le même, gardé quand l'hologramme s'éteint (annulation, vaisseau fini), sinon le fichier du joueur s'il l'a. */
    static @Nullable BlueprintData pose(Minecraft mc, UUID id) {
        BlueprintData p = projete(id);
        if (p != null) dernier = p;
        if (dernier != null && dernier.id().equals(id)) return dernier;
        Optional<BlueprintData> f = fichier(mc, id);
        return f == null ? null : f.orElse(null);
    }

    /** SpaceCraft cadre une boule autour du vaisseau : un vaisseau plat y paraît minuscule. On remplit le cadre, sans couper quand il tourne. */
    private static float zoom(BlueprintData plan, int l, int h) {
        Vec3i t = Chantier.taille(plan, 0);
        float plat = 0.5F * (float) Math.hypot(t.getX(), t.getZ()), haut = 0.46F * t.getY() + 0.41F * plat, parBloc = PreviewCamera.pixelsPerBlock(Math.min(l, h), PreviewCamera.radius(t.getX(), t.getY(), t.getZ()), 1);
        return Math.clamp(Math.min(0.46F * l / (plat * parBloc), 0.46F * h / (haut * parBloc)), 1, 2.5F);
    }

    /** Dessine le plan qui tourne lentement ; faux tant que l'image n'est pas prête. Coordonnées de l'écran. */
    static boolean dessiner(GuiGraphicsExtractor g, BlueprintData plan, int x0, int y0, int x1, int y1) {
        PreviewMesh m = PreviewMeshes.get(plan);
        if (m == null) return false;
        if (m.tooDetailed() || m.quadCount() == 0) return false;
        // l'image n'est redessinée que quand l'angle change : un demi-degré à la fois
        float lacet = Math.round((Util.getMillis() % 36000L) / 100F * 2) / 2F;
        ((GuiAccess) g).scrp$etat().addPicturesInPictureState(new BlueprintPreviewRenderState(m, new PreviewCamera.View(lacet, 24, zoom(plan, x1 - x0, y1 - y0)), x0, y0, x1, y1, null));
        return true;
    }
}
