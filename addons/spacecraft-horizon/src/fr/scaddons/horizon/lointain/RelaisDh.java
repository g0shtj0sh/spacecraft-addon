package fr.scaddons.horizon.lointain;

import com.seibel.distanthorizons.common.wrappers.chunk.ChunkWrapper;
import com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper;
import com.seibel.distanthorizons.core.world.DhApiWorldProxy;
import com.seibel.distanthorizons.core.api.internal.SharedApi;
import com.seibel.distanthorizons.core.api.internal.chunkUpdating.ChunkUpdateData;
import com.seibel.distanthorizons.core.util.threading.ThreadPoolUtil;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.ILevelWrapper;
import fr.scaddons.horizon.Horizon;
import java.util.concurrent.RejectedExecutionException;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Donne un chunk changé à Distant Horizons, droit dans sa file de conversion. Son entrée habituelle le refuserait : sur un
 * serveur qui a Distant Horizons, le joueur ne relit un chunk qu'une fois par dix minutes ; et son empreinte ne regarde qu'une
 * colonne sur quatre, une galerie étroite n'y change rien.
 */
public final class RelaisDh {
    private static boolean erreurDite;

    private RelaisDh() {
    }

    static boolean duServeur(LevelChunk chunk, boolean part) {
        if (!(chunk.getLevel() instanceof ServerLevel niveau)) return true;
        if (!part && niveau.getChunkSource().getChunkNow(chunk.getPos().x(), chunk.getPos().z()) != chunk) return true;
        return donner(chunk, ServerLevelWrapper.getWrapper(niveau), part);
    }

    /** Faux = pas maintenant, à redemander : la conversion en cours a peut-être lu l'état d'avant. */
    public static boolean donner(LevelChunk chunk, ILevelWrapper niveau, boolean part) {
        try {
            if (SharedApi.getAbstractDhWorld() == null) return false;
            if (DhApiWorldProxy.INSTANCE.tryGetReadOnly()) return true;
            var dh = niveau.getDhLevel();
            var file = SharedApi.WORLD_CHUNK_UPDATE_MANAGER.getByLevelWrapper(niveau);
            var fils = ThreadPoolUtil.getFileHandlerExecutor();
            if (dh == null || file == null || fils == null) return false;
            var copie = new ChunkWrapper(chunk, niveau);
            if (!part && file.contains(copie.getChunkPos())) return false;
            fils.execute(() -> {
                copie.createDhHeightMaps();
                file.addItemToUpdateQueue(copie.getChunkPos(), new ChunkUpdateData(copie, dh));
            });
            return true;
        } catch (RejectedExecutionException e) {
            return false;
        } catch (Exception | LinkageError e) {
            if (!erreurDite) Horizon.LOG.error("Terrain lointain : chunk changé non transmis à Distant Horizons", e);
            erreurDite = true;
            return true;
        }
    }
}
