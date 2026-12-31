package fr.scaddons.horizon.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.scaddons.horizon.reseau.Paquets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class HorizonClient implements ClientModInitializer {
    private static KeyMapping touche;

    @Override
    public void onInitializeClient() {
        ReglagesClient.charger();
        ChangementsClient.initialiser();
        ClientPlayNetworking.registerGlobalReceiver(Paquets.FormeVaisseau.TYPE, (p, c) -> Lointains.forme(p));
        ClientPlayNetworking.registerGlobalReceiver(Paquets.Mouvements.TYPE, (p, c) -> Lointains.mouvements(p));
        ClientPlayNetworking.registerGlobalReceiver(Paquets.Retrait.TYPE, (p, c) -> Lointains.retrait(p));
        ClientPlayConnectionEvents.JOIN.register((h, s, mc) -> {
            Lointains.vider();
            souhaiter();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(Lointains::vider));
        LevelExtractionEvents.END_EXTRACTION.register(Lointains::extraire);
        LevelRenderEvents.COLLECT_SUBMITS.register(Lointains::dessiner);
        // sans touche par défaut : aucune collision avec SpaceCraft
        touche = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_horizon.reglages", InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(), com.spacecraft.client.input.ModKeyMappings.CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Lointains.tick(mc);
            HorsChunks.tick(mc);
            while (touche.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new EcranReglages());
        });
        ClientCommandRegistrationCallback.EVENT.register((d, ctx) -> d.register(ClientCommands.literal("horizonclient")
            .executes(c -> {
                Minecraft mc = Minecraft.getInstance();
                mc.schedule(() -> mc.gui.setScreen(new EcranReglages()));
                return 1;
            })
            .then(ClientCommands.literal("etat").executes(c -> {
                String e = Lointains.etat();
                fr.scaddons.horizon.Horizon.LOG.info(e);
                c.getSource().sendFeedback(Component.literal(e));
                return 1;
            }))));
    }

    /** Dit au serveur ce qu'on veut voir ; sans l'addon en face, rien ne part. */
    static void souhaiter() {
        if (ClientPlayNetworking.canSend(Paquets.Souhait.TYPE))
            ClientPlayNetworking.send(new Paquets.Souhait(ReglagesClient.get().distanceVaisseaux));
    }
}
