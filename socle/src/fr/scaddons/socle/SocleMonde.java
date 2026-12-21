package fr.scaddons.socle;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Marques des blocs POSÉS DANS LE MONDE : une donnée attachée au chunk (API d'attachements de Fabric),
 * sauvegardée avec le chunk et envoyée aux joueurs qui voient ce chunk. Rien n'est ajouté aux blocs de SpaceCraft.
 */
public final class SocleMonde {
    private SocleMonde() {}

    public static final Identifier ID = Identifier.fromNamespaceAndPath(Socle.MOD_ID, "marques");

    public static final AttachmentType<Marques> TYPE = AttachmentRegistry.create(ID,
        b -> b.persistent(Marques.CODEC).syncWith(Marques.STREAM_CODEC, AttachmentSyncPredicate.all()));

    public static void init() {
        // charge la classe (enregistre le type d'attachement)
    }

    /** Marques du chunk déjà chargé (null si chunk absent). */
    public static Marques duChunk(ChunkAccess chunk) {
        return chunk == null ? null : ((AttachmentTarget) chunk).getAttached(TYPE);
    }

    private static LevelChunk chunk(Level level, BlockPos pos) {
        int cx = SectionPos.blockToSectionCoord(pos.getX()), cz = SectionPos.blockToSectionCoord(pos.getZ());
        if (level instanceof ServerLevel sl) return sl.getChunkSource().getChunkNow(cx, cz);
        return level.getChunkSource().getChunk(cx, cz, false);
    }

    public static int get(Level level, BlockPos pos) {
        Marques m = duChunk(chunk(level, pos));
        return m == null ? 0 : m.get(pos.asLong());
    }

    public static int get(Level level, BlockPos pos, Canal canal) {
        return canal.lire(get(level, pos));
    }

    /** Écrit la valeur entière des marques d'un bloc du monde (serveur). Vrai si changé. */
    public static boolean setBrut(ServerLevel level, BlockPos pos, int valeur) {
        LevelChunk chunk = chunk(level, pos);
        if (chunk == null) return false;
        AttachmentTarget at = (AttachmentTarget) chunk;
        Marques cur = at.getAttached(TYPE);
        if (cur == null && valeur == 0) return false;
        Marques next = cur == null ? new Marques() : cur.copie();
        if (!next.set(pos.asLong(), valeur)) return false;
        if (next.isEmpty()) at.removeAttached(TYPE);
        else at.setAttached(TYPE, next);
        chunk.markUnsaved();
        return true;
    }

    public static boolean set(ServerLevel level, BlockPos pos, Canal canal, int valeur) {
        return setBrut(level, pos, canal.ecrire(get(level, pos), valeur));
    }
}
