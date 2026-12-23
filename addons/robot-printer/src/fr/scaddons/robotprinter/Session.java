package fr.scaddons.robotprinter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

/**
 * Sait si le serveur s'est arrêté brutalement. Après un arrêt brutal, la station et le vaisseau peuvent avoir été enregistrés à des
 * moments différents : les stations de cette session-là recomptent leur séquestre d'après les blocs réellement présents.
 */
public final class Session {
    private static UUID courante = UUID.randomUUID();
    private static @Nullable UUID plantee;

    private Session() {}

    static void initialiser() {
        ServerLifecycleEvents.SERVER_STARTING.register(serveur -> {
            Path f = fichier(serveur);
            plantee = null;
            courante = UUID.randomUUID();
            try {
                if (Files.exists(f)) plantee = UUID.fromString(Files.readString(f).trim());
            } catch (IOException | IllegalArgumentException e) {
                RobotPrinterMod.LOG.warn("Repère de session illisible : {}", e.toString());
            }
            try {
                Files.createDirectories(f.getParent());
                Files.writeString(f, courante.toString());
            } catch (IOException e) {
                RobotPrinterMod.LOG.warn("Repère de session non écrit : {}", e.toString());
            }
            if (plantee != null) RobotPrinterMod.LOG.warn("Arrêt brutal détecté : les constructions en cours seront recomptées");
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(serveur -> {
            try {
                Files.deleteIfExists(fichier(serveur));
            } catch (IOException e) {
                RobotPrinterMod.LOG.warn("Repère de session non effacé : {}", e.toString());
            }
        });
    }

    private static Path fichier(MinecraftServer serveur) {
        return serveur.getWorldPath(LevelResource.ROOT).resolve("data").resolve("sc_robot_printer.session");
    }

    public static UUID courante() {
        return courante;
    }

    public static boolean plantee(@Nullable UUID session) {
        return session != null && session.equals(plantee);
    }
}
