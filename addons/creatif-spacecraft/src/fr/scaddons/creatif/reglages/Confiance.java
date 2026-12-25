package fr.scaddons.creatif.reglages;

import com.spacecraft.access.AccessRules;
import com.spacecraft.blueprint.BlueprintData;
import fr.scaddons.creatif.Creatif;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * À qui est ce plan ? SIEN : capturé ici par le poseur (sceau vérifié), ou plan à son nom qu'il a confirmé en jeu : tout revient.
 * ALLIE : capturé ici par quelqu'un de sa faction : réglages, programmes à l'arrêt. AUTRE : tout le reste.
 */
public enum Confiance {
    AUTRE, ALLIE, SIEN;

    private static final int MAX_LIGNES = 10_000;
    private static @Nullable Set<String> confirmes;
    /** Plans à confirmer proposés à chaque joueur (identifiant du plan -> ligne à retenir) : seul un plan proposé peut l'être. */
    private static final Map<UUID, Map<UUID, String>> PROPOSES = new LinkedHashMap<>();

    static Confiance de(Level level, BlueprintData plan, @Nullable UUID poseur, @Nullable String nom) {
        UUID auteur = plan.author();
        if (auteur == null || poseur == null) return AUTRE;
        if (auteur.equals(poseur)) return Signature.prouve(plan, poseur) || confirme(plan, poseur) ? SIEN : AUTRE;
        return Signature.prouve(plan, auteur) && AccessRules.ownersAllied(level, poseur, nom, auteur, plan.authorName()) ? ALLIE : AUTRE;
    }

    private static String ligne(BlueprintData plan, UUID joueur) {
        return joueur + " " + Signature.empreinteTexte(plan);
    }

    private static Path fichier() {
        return FabricLoader.getInstance().getConfigDir().resolve("sc_creatif-plans-confirmes.txt");
    }

    private static Set<String> confirmes() {
        if (confirmes == null) {
            confirmes = new HashSet<>();
            try {
                if (Files.isRegularFile(fichier())) confirmes.addAll(Files.readAllLines(fichier()));
            } catch (IOException | RuntimeException e) {
                Creatif.log("plans confirmés illisibles (" + e + ")");
            }
        }
        return confirmes;
    }

    private static boolean confirme(BlueprintData plan, UUID joueur) {
        return !confirmes().isEmpty() && confirmes().contains(ligne(plan, joueur));
    }

    /** Plan au nom du joueur, pas prouvé : il pourra dire « c'est bien le mien ». */
    static void proposer(BlueprintData plan, UUID joueur) {
        Map<UUID, String> siens = PROPOSES.computeIfAbsent(joueur, k -> new LinkedHashMap<>());
        siens.put(plan.id(), ligne(plan, joueur));
        while (siens.size() > 16) siens.remove(siens.keySet().iterator().next());
    }

    /** Clic du joueur sur la proposition. Faux : rien ne lui a été proposé pour ce plan. */
    public static boolean confirmer(UUID joueur, UUID plan) {
        String l = PROPOSES.getOrDefault(joueur, Map.of()).get(plan);
        if (l == null || confirmes().size() >= MAX_LIGNES) return false;
        if (confirmes().add(l)) {
            try {
                Files.write(fichier(), List.of(l), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                Creatif.log("plan confirmé pour cette partie seulement (" + e + ")");
            }
        }
        return true;
    }
}
