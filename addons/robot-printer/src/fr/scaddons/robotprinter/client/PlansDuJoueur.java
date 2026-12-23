package fr.scaddons.robotprinter.client;

import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintIndex;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.blueprint.BlueprintRef;
import com.spacecraft.client.projection.ClientBlueprintLibrary;
import fr.scaddons.robotprinter.PlanPayload;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Tous les plans du joueur : les objets Plan de son inventaire, puis sa bibliothèque (dossier « blueprints »). */
final class PlansDuJoueur {
    /** case = -1 pour un fichier de la bibliothèque. */
    record Plan(UUID id, String nom, int blocs, int case_) {}

    private static boolean envoi;

    private PlansDuJoueur() {}

    static List<Plan> lire(Minecraft mc) {
        List<Plan> l = new ArrayList<>();
        if (mc.player == null) return l;
        Inventory inv = mc.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            BlueprintRef r = BlueprintItem.ref(inv.getItem(i));
            if (r != null) l.add(new Plan(r.id(), r.name(), r.blocks(), i));
        }
        for (BlueprintIndex.Entry e : ClientBlueprintLibrary.library(mc).index().sorted()) l.add(new Plan(e.id(), e.info().name(), e.info().blocks(), -1));
        return l;
    }

    /** Lit le fichier hors du fil du jeu, puis l'envoie à la station ouverte. */
    static void envoyer(Minecraft mc, int menu, UUID id, boolean file) {
        @Nullable Path fichier = ClientBlueprintLibrary.library(mc).file(id).orElse(null);
        if (envoi || fichier == null) return;
        envoi = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return BlueprintFiles.encodeTransfer(BlueprintFiles.read(fichier).data());
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }, Util.ioPool()).whenCompleteAsync((octets, erreur) -> {
            envoi = false;
            if (octets != null && mc.getConnection() != null && ClientPlayNetworking.canSend(PlanPayload.TYPE)) ClientPlayNetworking.send(new PlanPayload(menu, file, octets));
        }, mc);
    }
}
