package fr.scaddons.robotprinter;

import com.spacecraft.ship.ShipEntity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

/** Les vaisseaux que les stations connaissent : un fichier par vaisseau, dans la sauvegarde du monde. */
final class Memoire {
    private static final Map<UUID, Reference> CONNUS = new HashMap<>();
    private static @Nullable Path dossier;

    private Memoire() {}

    static void initialiser() {
        ServerLifecycleEvents.SERVER_STARTED.register(serveur -> {
            CONNUS.clear();
            dossier = serveur.getWorldPath(LevelResource.ROOT).resolve("data").resolve("sc_robot_printer").resolve("vaisseaux");
            if (!Files.isDirectory(dossier)) return;
            try (Stream<Path> l = Files.list(dossier)) {
                l.filter(f -> f.toString().endsWith(".nbt")).forEach(Memoire::lire);
            } catch (IOException e) {
                RobotPrinterMod.LOG.warn("Vaisseaux mémorisés illisibles : {}", e.toString());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(serveur -> { CONNUS.clear(); dossier = null; });
    }

    private static void lire(Path f) {
        try {
            Reference.CODEC.parse(NbtOps.INSTANCE, NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap()))
                .resultOrPartial(e -> RobotPrinterMod.LOG.warn("Vaisseau mémorisé {} illisible : {}", f.getFileName(), e)).ifPresent(r -> CONNUS.put(r.vaisseau, r));
        } catch (IOException | RuntimeException e) {
            RobotPrinterMod.LOG.warn("Vaisseau mémorisé {} illisible : {}", f.getFileName(), e.toString());
        }
    }

    /** Ce que ce vaisseau doit être, s'il est connu sous ce propriétaire. */
    static @Nullable Reference de(ShipEntity ship) {
        Reference r = CONNUS.get(ship.getUUID());
        return r != null && r.proprio.equals(ship.owner()) ? r : null;
    }

    static List<Reference> deJoueur(UUID joueur) {
        return CONNUS.values().stream().filter(r -> r.proprio.equals(joueur)).sorted(Comparator.comparingLong((Reference r) -> r.date).reversed()).toList();
    }

    static void retenir(Reference r) {
        CONNUS.put(r.vaisseau, r);
        List<Reference> siens = deJoueur(r.proprio);
        for (Reference trop : siens.subList(Math.min(siens.size(), Regles.MEMOIRE_MAX), siens.size())) oublier(trop.vaisseau);
        if (dossier == null || !(Reference.CODEC.encodeStart(NbtOps.INSTANCE, r).result().orElse(null) instanceof CompoundTag t)) return;
        try {
            Files.createDirectories(dossier);
            Path tmp = dossier.resolve(r.vaisseau + ".tmp");
            NbtIo.writeCompressed(t, tmp);
            Files.move(tmp, fichier(r.vaisseau), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            RobotPrinterMod.LOG.warn("Vaisseau {} pas mémorisé sur disque : {}", r.vaisseau, e.toString());
        }
    }

    static void oublier(UUID vaisseau) {
        if (CONNUS.remove(vaisseau) == null || dossier == null) return;
        try {
            Files.deleteIfExists(fichier(vaisseau));
        } catch (IOException e) {
            RobotPrinterMod.LOG.warn("Vaisseau mémorisé {} pas effacé : {}", vaisseau, e.toString());
        }
    }

    private static Path fichier(UUID vaisseau) {
        return dossier.resolve(vaisseau + ".nbt");
    }
}
