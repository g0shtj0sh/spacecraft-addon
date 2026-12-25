package fr.scaddons.robotprinter.client;

import fr.scaddons.robotprinter.Etat2Payload;
import fr.scaddons.robotprinter.EtatPayload;
import fr.scaddons.robotprinter.RobotPrinterMod;
import fr.scaddons.robotprinter.StationMenu;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.gui.screens.MenuScreens;

public final class RobotPrinterClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(RobotPrinterMod.MENU, StationScreen::new);
        Modeles.enregistrer();
        BlockEntityRendererRegistry.register(RobotPrinterMod.STATION_ENTITE, c -> new StationRenderer());
        ListeCourses.initialiser();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> StationRenderer.menage());
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> { StationRenderer.oublier(); Apercus.oublier(); });
        ClientPlayNetworking.registerGlobalReceiver(EtatPayload.TYPE, (p, c) -> {
            if (!(c.player().containerMenu instanceof StationMenu m) || m.containerId != p.menu()) return;
            m.etat = p;
            ListeCourses.suivre(p);
        });
        ClientPlayNetworking.registerGlobalReceiver(Etat2Payload.TYPE, (p, c) -> {
            if (c.player().containerMenu instanceof StationMenu m && m.containerId == p.menu()) m.etat2 = p;
        });
    }
}
