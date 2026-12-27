package fr.scaddons.utilities.client;

import fr.scaddons.utilities.JukeboxEnvois;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class JukeboxClient implements ClientModInitializer {
    @Override public void onInitializeClient() { ClientPlayNetworking.registerGlobalReceiver(JukeboxEnvois.Catalogue.TYPE, (p, c) -> { if (c.client().gui.screen() instanceof EcranJukebox e && e.getMenu().containerId == p.menu()) e.recevoir(p); }); SonYoutube.initialiser(); Question.initialiser(); }
}
