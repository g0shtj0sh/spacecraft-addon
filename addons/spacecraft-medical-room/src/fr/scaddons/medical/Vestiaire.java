package fr.scaddons.medical;

import com.spacecraft.grid.GridContext;
import com.spacecraft.survival.SuitStation;
import fr.spacecraftsuit.SetLookPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Le vestiaire : l'écran de SpaceCraft Suit (© 2026 Maxou, MIT) ne s'ouvre et n'est accepté que devant un SUIT qui marche.
 * Le mod de Maxou est embarqué tel quel : on reprend son récepteur réseau, on vérifie, puis on lui repasse le message.
 */
final class Vestiaire {
    private static final Map<UUID, SuitBlockEntity> OUVERTS = new HashMap<>();
    private static ServerPlayNetworking.PlayPayloadHandler<SetLookPayload> recepteur;

    private Vestiaire() {}

    static void initialiser() {
        PayloadTypeRegistry.clientboundPlay().register(OuvrirVestiairePayload.TYPE, OuvrirVestiairePayload.CODEC);
        // au démarrage du monde, tous les mods sont prêts : le récepteur de Suit existe, quel que soit l'ordre de chargement
        ServerLifecycleEvents.SERVER_STARTING.register(serveur -> filtrer());
        ServerLifecycleEvents.SERVER_STOPPED.register(serveur -> OUVERTS.clear());
        ServerPlayConnectionEvents.DISCONNECT.register((connexion, serveur) -> OUVERTS.remove(connexion.player.getUUID()));
    }

    @SuppressWarnings("unchecked")
    private static void filtrer() {
        if (recepteur != null) return;      // monde solo rouvert : déjà en place
        recepteur = (ServerPlayNetworking.PlayPayloadHandler<SetLookPayload>) ServerPlayNetworking.unregisterGlobalReceiver(SetLookPayload.TYPE.id());
        if (recepteur == null) {
            MedicalMod.LOG.error("SpaceCraft Suit n'écoute plus les tenues : vestiaire sans effet");
            return;
        }
        ServerPlayNetworking.registerGlobalReceiver(SetLookPayload.TYPE, (tenue, contexte) -> {
            if (permis(contexte.player())) recepteur.receive(tenue, contexte);
            else contexte.player().sendOverlayMessage(Component.translatable("gui.sc_medical.vestiaire_ferme"));
        });
    }

    static void ouvrir(ServerPlayer joueur, SuitBlockEntity suit) {
        if (!ServerPlayNetworking.canSend(joueur, OuvrirVestiairePayload.TYPE)) return;
        OUVERTS.put(joueur.getUUID(), suit);
        ServerPlayNetworking.send(joueur, new OuvrirVestiairePayload());
    }

    /** Encore à portée, avec le droit d'accès, et le bloc toujours là, soudé et alimenté. */
    static boolean permis(ServerPlayer joueur) {
        SuitBlockEntity suit = OUVERTS.get(joueur.getUUID());
        if (suit == null) return false;
        GridContext context = suit.gridContext();
        if (context != null && suit.isWorking() && suit.stillValid(joueur) && SuitStation.powered(context, suit.gridPos())) return true;
        OUVERTS.remove(joueur.getUUID());
        return false;
    }
}
