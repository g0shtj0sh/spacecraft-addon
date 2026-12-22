package fr.scaddons.peinture.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.scaddons.peinture.Painter;
import fr.scaddons.peinture.PaintGunItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Touche du menu radial (CTRL gauche par défaut, réglable dans Options > Contrôles > SpaceCraft).
 * CTRL sert aussi au sprint en vanilla : on lit donc l'état PHYSIQUE de la touche (pas KeyMapping.isDown, qui peut être
 * pris par le sprint), et le menu ne s'ouvre que pistolet en main.
 */
public final class PaintWheelKey {
    private static KeyMapping mapping;
    private static boolean wasHeld;

    private PaintWheelKey() {
    }

    public static void init() {
        mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_painter.wheel", InputConstants.Type.KEYSYM,
            InputConstants.KEY_LCONTROL, com.spacecraft.client.input.ModKeyMappings.CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(PaintWheelKey::tick);
    }

    static boolean isHeld(InputConstants.Key key) {
        if (key == null || key == InputConstants.UNKNOWN) return false;
        if (key.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key.getValue());
        }
        return mapping.isDown(); // touche liée à un bouton de souris
    }

    private static void tick(Minecraft mc) {
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
        boolean held = isHeld(key);
        if (held && !wasHeld && mc.gui.screen() == null && mc.player != null) {
            ItemStack gun = gunInHand(mc);
            if (gun != null) {
                mc.gui.setScreen(new PaintWheelScreen(key, PaintGunItem.color(gun), PaintGunItem.secondaire(gun)));
            }
        }
        wasHeld = held;
    }

    private static ItemStack gunInHand(Minecraft mc) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack s = mc.player.getItemInHand(hand);
            if (s.getItem() instanceof PaintGunItem) return s;
        }
        return null;
    }
}
