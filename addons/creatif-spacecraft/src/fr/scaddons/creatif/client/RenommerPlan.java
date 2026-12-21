package fr.scaddons.creatif.client;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFileNames;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintIndex;
import com.spacecraft.blueprint.BlueprintLibrary;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;

/**
 * Renommer un plan du dossier blueprints : on réécrit le fichier avec le nouveau nom (même identifiant, donc les plans
 * déjà écrits avec lui restent valables), sous un nom de fichier tiré du nouveau nom, puis on supprime l'ancien fichier.
 * Le nouveau fichier est écrit AVANT d'effacer l'ancien : en cas d'erreur, rien n'est perdu.
 */
final class RenommerPlan {
    private RenommerPlan() {}

    /** Renvoie null si tout va bien, sinon le message d'erreur. */
    static String renommer(BlueprintLibrary library, BlueprintIndex.Entry entry, String nouveauNom) {
        String nom = BlueprintData.sanitizeName(nouveauNom);
        if (nom.isBlank()) return "nom vide";
        if (nom.equals(entry.info().name())) return null;
        try {
            Path ancien = library.file(entry.id()).orElseThrow(() -> new IOException("fichier introuvable"));
            BlueprintData data = BlueprintFiles.read(ancien).data();
            CompoundTag tag = BlueprintFiles.encode(data);
            tag.putString("name", nom);
            String fichier = BlueprintFiles.writeNew(library.directory(), BlueprintFileNames.stem(nom),
                tmp -> BlueprintFiles.writeCompressed(tag, tmp), key -> false);
            if (!fichier.equals(ancien.getFileName().toString())) Files.deleteIfExists(ancien);
            return null;
        } catch (IOException | RuntimeException e) {
            return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
    }
}
