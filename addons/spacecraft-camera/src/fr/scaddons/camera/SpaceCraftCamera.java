package fr.scaddons.camera;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class SpaceCraftCamera implements ClientModInitializer {
    static final boolean SPACECRAFT = FabricLoader.getInstance().isModLoaded("spacecraft");
    private static final int TICKS_ENTRE_ECRITURES = 100;

    private static KeyMapping reglages, zoom, longueVue;

    @Override
    public void onInitializeClient() {
        Reglages.lire();
        KeyMapping.Category categorie = SPACECRAFT ? AvecSpaceCraft.categorie() : KeyMapping.Category.MISC;
        reglages = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_camera.reglages", InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(), categorie));
        longueVue = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_camera.longue_vue", InputConstants.Type.KEYSYM, InputConstants.KEY_U, categorie));
        if (!SPACECRAFT) {
            zoom = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_camera.zoom", InputConstants.Type.KEYSYM, InputConstants.KEY_LALT, categorie));
        }
        ClientTickEvents.END_CLIENT_TICK.register(SpaceCraftCamera::tick);
        ClientPlayConnectionEvents.JOIN.register((l, s, mc) -> {
            VueLibre.replacer();
            Zoom.couper();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((l, mc) -> Reglages.enregistrer());
        ClientCommandRegistrationCallback.EVENT.register((d, contexte) -> d.register(ClientCommands.literal("sc_camera")
            .executes(c -> {
                Minecraft mc = Minecraft.getInstance();
                mc.schedule(() -> mc.gui.setScreen(new EcranReglages()));
                return 1;
            })
            .then(ClientCommands.literal("etat").executes(c -> {
                c.getSource().sendFeedback(Component.literal(VueLibre.etat()));
                return 1;
            }))));
    }

    static KeyMapping toucheZoom() {
        return SPACECRAFT ? AvecSpaceCraft.toucheZoom() : zoom;
    }

    static KeyMapping toucheLongueVue() {
        return longueVue;
    }

    private static void tick(Minecraft mc) {
        while (reglages.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new EcranReglages());
        if (mc.player != null && mc.player.tickCount % TICKS_ENTRE_ECRITURES == 0) Reglages.enregistrer();
    }
}
