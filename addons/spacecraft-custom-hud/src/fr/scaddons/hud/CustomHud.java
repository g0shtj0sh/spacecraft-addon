package fr.scaddons.hud;

import com.mojang.blaze3d.platform.InputConstants;
import fr.scaddons.hud.client.EditorScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** SpaceCraft Custom HUD : mode édition du HUD SpaceCraft + thème de couleurs. Client seulement. */
public final class CustomHud implements ClientModInitializer {
    public static final String MOD_ID = "sc_custom_hud";
    public static final Logger LOG = LoggerFactory.getLogger("sc_custom_hud");
    private static KeyMapping editKey;

    @Override
    public void onInitializeClient() {
        editKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_custom_hud.edit", InputConstants.Type.KEYSYM,
            InputConstants.KEY_F6, com.spacecraft.client.input.ModKeyMappings.CATEGORY));
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
            HudConfig.load();
            HudWrap.install();
        });
        ClientTickEvents.END_CLIENT_TICK.register(CustomHud::tick);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> HudCommands.register(dispatcher));
    }

    private static void tick(Minecraft mc) {
        InfoRows.tick(mc);
        HudCommands.tick(mc);
        while (editKey.consumeClick()) {
            if (mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new EditorScreen());
        }
    }
}
