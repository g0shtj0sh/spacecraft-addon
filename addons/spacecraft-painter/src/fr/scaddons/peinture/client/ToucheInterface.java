package fr.scaddons.peinture.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.client.ship.PilotView;
import com.spacecraft.client.suit.ClientSuit;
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
 * Un écran ouvert coupe les commandes de vol de SpaceCraft : aux commandes d'un vaisseau, l'interface ne s'ouvre donc pas.
 * Au jetpack, si « Descendre » est sur la même touche, un appui bref ouvre l'interface et un appui long fait descendre.
 */
public final class ToucheInterface {
    /** Au-delà (0,3 s), un appui au jetpack est une descente, pas une ouverture. */
    private static final int APPUI_BREF_TICKS = 6;
    private static final int AUCUN_APPUI = -1;

    private static KeyMapping mapping;
    private static boolean wasHeld;
    private static int ticksAppui = AUCUN_APPUI;

    private ToucheInterface() {
    }

    public static void init() {
        mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_painter.wheel", InputConstants.Type.KEYSYM,
            InputConstants.KEY_LCONTROL, ModKeyMappings.CATEGORY));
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
        if (mc.player == null || mc.gui.screen() != null || PilotView.isControlling()) {
            ticksAppui = AUCUN_APPUI;
        } else if (appui && !wasHeld) {
            if (descendAuJetpack(mc, key)) ticksAppui = 0;
            else ouvrir(mc, key);
        }
        if (ticksAppui != AUCUN_APPUI) {
            if (!held) {
                ticksAppui = AUCUN_APPUI;
                ouvrir(mc, key);
            } else if (++ticksAppui > APPUI_BREF_TICKS) {
                ticksAppui = AUCUN_APPUI;
            }
        }
        wasHeld = held;
    }

    private static boolean descendAuJetpack(Minecraft mc, InputConstants.Key key) {
        return KeyMappingHelper.getBoundKeyOf(ModKeyMappings.SHIP_DOWN).equals(key) && ClientSuit.jetpackEngaged(mc.player);
    }

    private static void ouvrir(Minecraft mc, InputConstants.Key key) {
        ItemStack gun = gunInHand(mc);
        if (gun != null) {
            mc.gui.setScreen(new SelecteurScreen(key, PaintGunItem.color(gun), PaintGunItem.secondaire(gun)));
        }
    }

    private static ItemStack gunInHand(Minecraft mc) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack s = mc.player.getItemInHand(hand);
            if (s.getItem() instanceof PaintGunItem) return s;
        }
        return null;
    }
}
