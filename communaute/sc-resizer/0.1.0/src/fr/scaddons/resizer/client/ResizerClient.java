package fr.scaddons.resizer.client;

import fr.scaddons.resizer.ResizerMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;

public final class ResizerClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Rendu.declarer();
        KeyMappingHelper.registerKeyMapping(ModeTaille.TOUCHE);
        ClientTickEvents.START_CLIENT_TICK.register(ModeTaille::tic);
        ClientPreAttackCallback.EVENT.register((mc, j, appuis) -> ModeTaille.attaque(appuis));
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, ResizerMod.id("size"), Affichage::dessiner);
    }
}
