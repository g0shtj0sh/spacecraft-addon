package fr.scaddons.peinture.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.scaddons.peinture.PaintGunItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Touche de l'interface des couleurs (CTRL gauche par défaut, réglable dans Options > Contrôles > SpaceCraft).
 * L'identifiant garde le mot « wheel » de l'ancienne roue : le changer ferait perdre la touche choisie par le joueur.
 * CTRL sert aussi au sprint : Minecraft prévient toutes les touches liées au même bouton. On compte les appuis (un appui
 * plus court qu'un tick compte) et on ignore ceux d'une touche restée tenue, que le clavier répète.
 */
public final class ToucheInterface {
    private static KeyMapping mapping;
    private static boolean wasHeld;

    private ToucheInterface() {
    }

    public static void init() {
        mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_painter.wheel", InputConstants.Type.KEYSYM,
            InputConstants.KEY_LCONTROL, com.spacecraft.client.input.ModKeyMappings.CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(ToucheInterface::tick);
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
        boolean held = isHeld(key), appui = false;
        while (mapping.consumeClick()) appui = true;
        if (appui && !wasHeld && mc.gui.screen() == null && mc.player != null) {
            ItemStack gun = gunInHand(mc);
            if (gun != null) {
                mc.gui.setScreen(new SelecteurScreen(key, PaintGunItem.color(gun), PaintGunItem.secondaire(gun)));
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
