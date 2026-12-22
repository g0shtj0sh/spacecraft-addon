package fr.scaddons.vitres.client;

import fr.scaddons.socle.client.verre.VerreClient;
import net.fabricmc.api.ClientModInitializer;

public final class VitresClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        VerreClient.init();
    }
}
