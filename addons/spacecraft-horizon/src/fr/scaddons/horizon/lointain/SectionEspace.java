package fr.scaddons.horizon.lointain;

import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.common.wrappers.chunk.ChunkWrapper;
import com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper;
import com.seibel.distanthorizons.common.wrappers.worldGeneration.chunkFileHandling.ChunkCompoundTagParser;
import com.seibel.distanthorizons.common.wrappers.worldGeneration.chunkFileHandling.ChunkFileReader;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.dataObjects.transformers.LodDataBuilder;
import com.seibel.distanthorizons.core.generation.DhLightingEngine;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.seibel.distanthorizons.core.pos.DhChunkPos;
import com.seibel.distanthorizons.core.util.ExceptionUtil;
import com.seibel.distanthorizons.core.wrapperInterfaces.chunk.IChunkWrapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.blending.Blender;

/**
 * Une section de 4 x 4 chunks de l'espace. Le générateur de SpaceCraft remplit des chunks temporaires, jamais écrits dans le
 * monde, puis Distant Horizons les convertit comme il le fait d'un vrai chunk : même résultat des deux côtés. Un astéroïde
 * ne dépend pas de ses voisins, d'où 16 chunks ici contre 400 (bordure de 8) dans le générateur de Distant Horizons.
 */
final class SectionEspace {
    static final int COTE = 4;

    private final ServerLevelWrapper niveau;
    private final IDhServerLevel niveauDh;
    private final ServerLevel monde;
    private final ChunkGenerator generateur;
    private final Path regions;
    private final ChampLointain champ;

    SectionEspace(ServerLevelWrapper niveau, IDhServerLevel niveauDh) {
        this.niveau = niveau;
        this.niveauDh = niveauDh;
        this.monde = niveau.getLevel();
        this.generateur = monde.getChunkSource().getGenerator();
        this.regions = niveau.getMcSaveFolder().toPath().resolveSibling("region");
        this.champ = new ChampLointain(niveau);
    }

    void remplir(FullDataSourceV2 section, int chunkX, int chunkZ, byte detail) {
        if (detail > 0) {
            champ.remplir(section, chunkX << 4, chunkZ << 4, detail, EDhApiWorldGenerationStep.SURFACE);
            return;
        }
        // Presque tout l'espace est vide : rien à fabriquer s'il n'y a ni astéroïde ni chunk enregistré.
        if (!enregistree(chunkX, chunkZ) && champ.vide(chunkX << 4, chunkZ << 4, COTE << 4)) {
            champ.remplir(section, chunkX << 4, chunkZ << 4, detail, EDhApiWorldGenerationStep.LIGHT);
            return;
        }
        ArrayList<IChunkWrapper> chunks = new ArrayList<>(COTE * COTE);
        boolean relu = false;
        for (int x = chunkX; x < chunkX + COTE; x++) {
            for (int z = chunkZ; z < chunkZ + COTE; z++) {
                ChunkPos pos = new ChunkPos(x, z);
                ChunkWrapper c = lire(pos);
                if (c != null) {
                    relu = true;
                    Lointain.CHUNKS_RELUS.increment();
                } else c = fabriquer(pos, true);
                chunks.add(c);
            }
        }
        // Aucun bloc d'astéroïde n'éclaire : la lumière ne se calcule que s'il y a un vrai chunk dans la section.
        int cielMax = niveau.hasSkyLight() ? 15 : 0;
        for (IChunkWrapper c : chunks) {
            if (c.isDhBlockLightingCorrect()) continue;
            if (relu) DhLightingEngine.INSTANCE.bakeChunkBlockLighting(c, chunks, cielMax);
            else c.setIsDhBlockLightCorrect(true);
        }
        boolean empreintes = !Config.Common.LodBuilding.disableUnchangedChunkCheck.get();
        HashMap<DhChunkPos, Integer> parPosition = new HashMap<>();
        for (IChunkWrapper c : chunks) {
            try (FullDataSourceV2 donnees = LodDataBuilder.createFromChunk(niveau, c)) {
                if (donnees == null) throw new IllegalStateException("Chunk " + c.getChunkPos() + " non converti");
                section.updateFromDataSource(donnees);
            }
            if (empreintes) parPosition.put(c.getChunkPos(), c.getBlockBiomeHashCode());
        }
        if (empreintes) niveauDh.saveChunkHashes(parPosition);
    }

    /**
     * Chunk déjà enregistré dans le monde, ou {@code null}. Distant Horizons prend un chunk enregistré entièrement vide pour un
     * chunk absent : un astéroïde miné jusqu'au bout reviendrait neuf au loin. Ici, il reste vide.
     */
    private ChunkWrapper lire(ChunkPos pos) {
        // Lire une région absente créerait son fichier.
        if (!enregistree(pos.x(), pos.z())) return null;
        CompoundTag tag = monde.getChunkSource().chunkMap.read(pos).join().orElse(null);
        if (tag == null || !ChunkStatus.byName(tag.getStringOr("Status", "minecraft:empty")).isOrAfter(ChunkStatus.NOISE)) return null;
        ChunkWrapper c = ChunkCompoundTagParser.createFromTag(monde, niveauDh, pos, tag);
        if (c == null) return fabriquer(pos, false);
        var lumieres = ChunkCompoundTagParser.readLight(c.getChunk(), tag);
        if (lumieres != null && lumieres.blockLightStorage != null && !lumieres.blockLightStorage.isEmpty()) {
            c.setBlockLightStorage(lumieres.blockLightStorage);
            c.setIsDhBlockLightCorrect(true);
        }
        if (lumieres != null && lumieres.skyLightStorage != null && !lumieres.skyLightStorage.isEmpty()) {
            c.setSkyLightStorage(lumieres.skyLightStorage);
            c.setIsDhSkyLightCorrect(true);
        }
        return c;
    }

    private boolean enregistree(int chunkX, int chunkZ) {
        return Files.exists(regions.resolve("r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca"));
    }

    private ChunkWrapper fabriquer(ChunkPos pos, boolean blocs) {
        ProtoChunk chunk = ChunkFileReader.CreateProtoChunk(monde, pos);
        var alea = monde.getChunkSource().randomState();
        // Sur un fil de Distant Horizons, les exécuteurs de Minecraft travaillent sur place : rien à attendre, rien d'emprunté.
        // Le générateur d'astéroïdes n'utilise ni le mélangeur ni les structures.
        attendre(generateur.createBiomes(alea, Blender.empty(), null, chunk));
        if (blocs) attendre(generateur.fillFromNoise(Blender.empty(), alea, null, chunk));
        ChunkWrapper c = new ChunkWrapper(chunk, niveau);
        c.trySetStatus(ChunkStatus.FEATURES);
        c.createDhHeightMaps();
        return c;
    }

    private static void attendre(CompletableFuture<ChunkAccess> f) {
        f.join();
    }

    static boolean fermeture(Throwable e) {
        while (e instanceof CompletionException && e.getCause() != null) e = e.getCause();
        return ExceptionUtil.isShutdownException(e);
    }
}
