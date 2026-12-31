package fr.scaddons.horizon.client;

import com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper;
import fr.scaddons.horizon.lointain.Changements;
import fr.scaddons.horizon.lointain.Lointain;
import fr.scaddons.horizon.lointain.RelaisDh;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Le joueur sur un serveur, avec ou sans Distant Horizons en face : son paysage suit les blocs qu'il voit changer. En solo, le serveur du jeu s'en charge. */
final class ChangementsClient {
    private ChangementsClient() {
    }

    static void initialiser() {
        if (!Lointain.branche()) return;
        ClientPlayConnectionEvents.JOIN.register((h, s, mc) ->
            Changements.client = mc.getSingleplayerServer() == null ? new Changements(40, 200, Relais::donner) : null);
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> Changements.client = null);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Changements file = Changements.client;
            if (file != null && mc.level != null) file.tick();
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((niveau, chunk) -> {
            Changements file = Changements.client;
            if (file != null) file.decharger(chunk);
        });
    }

    /** À part : charge les classes de Distant Horizons seulement au premier envoi. */
    private static final class Relais {
        static boolean donner(LevelChunk chunk, boolean part) {
            return !(chunk.getLevel() instanceof ClientLevel niveau) || RelaisDh.donner(chunk, ClientLevelWrapper.getWrapper(niveau), part)
                || niveau != Minecraft.getInstance().level;   // monde quitté : plus rien à redemander
        }
    }
}
