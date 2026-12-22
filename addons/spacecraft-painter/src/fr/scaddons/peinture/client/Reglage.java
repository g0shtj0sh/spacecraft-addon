package fr.scaddons.peinture.client;

import fr.scaddons.peinture.Peinture;
import fr.scaddons.peinture.ReglerPayload;
import fr.scaddons.peinture.SetColorPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Envoie au serveur le réglage du pistolet. */
final class Reglage {
    private Reglage() {}

    static void envoyer(Peinture p, int secondaire) {
        if (p.peinte()) Palette.recente(p.rvb());
        if (ClientPlayNetworking.canSend(ReglerPayload.TYPE)) {
            ClientPlayNetworking.send(new ReglerPayload(p.peinte(), p.rvb(), p.materiau().ordinal(), secondaire));
        } else if (ClientPlayNetworking.canSend(SetColorPayload.TYPE)) { // serveur resté en 0.6 : couleur d'origine la plus proche
            ClientPlayNetworking.send(new SetColorPayload(p.proche().ordinal()));
        }
    }
}
