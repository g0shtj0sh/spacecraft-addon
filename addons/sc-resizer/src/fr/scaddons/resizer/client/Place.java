package fr.scaddons.resizer.client;

import fr.scaddons.resizer.client.mixin.ChatAcces;
import fr.scaddons.resizer.client.mixin.HudAcces;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Place libre au-dessus de la barre d'objets : jamais sur les cœurs, la faim, l'expérience, le nom de l'objet, un message ni le chat. */
final class Place {
    /** Un message du chat reste affiché 10 s (200 tics) quand le chat est fermé. */
    private static final int CHAT = 200;

    private Place() {}

    /** Bas du bandeau, en points d'interface. Les hauteurs sont celles que Minecraft utilise dans Hud. */
    static float bas(Minecraft mc, GuiGraphicsExtractor g, float haut) {
        int h = g.guiHeight();
        boolean survie = mc.gameMode.canHurtPlayer();
        float bas = survie ? h - jauges(mc.player) - 2 : mc.player.connection.getWaypointManager().hasWaypoints() ? h - 31 : h - 24;
        HudAcces hud = (HudAcces) mc.gui.hud;
        if (hud.scresizer$nomVisible() > 0) bas = Math.min(bas, h - (survie ? 62 : 48));
        // Message au centre (h - 72 à h - 64) : on passe au-dessus s'il nous toucherait.
        boolean message = hud.scresizer$messageVisible() > 0 && hud.scresizer$message() != null && !hud.scresizer$message().getString().isEmpty();
        if (message && bas > h - 74 && bas - haut < h - 62) bas = h - 75;
        return bas;
    }

    /** Hauteur prise par les cœurs, l'armure, la faim et l'air. */
    private static int jauges(LocalPlayer j) {
        int rangs = Mth.ceil((j.getAttributeValue(Attributes.MAX_HEALTH) + j.getAbsorptionAmount()) / 20), gauche = 39 + (rangs - 1) * Math.max(10 - (rangs - 2), 3), droite = 39;
        if (j.getArmorValue() > 0) gauche += 10;
        if (j.getVehicle() instanceof LivingEntity v && v.showVehicleHealth()) droite += (Math.min(30, (int) (v.getMaxHealth() + .5F) / 2) - 1) / 10 * 10;
        if (j.getAirSupply() < j.getMaxAirSupply()) droite += 10;
        return Math.max(gauche, droite);
    }

    /** Bord gauche : centré, sauf si des lignes du chat occupent cette place. */
    static float gauche(Minecraft mc, GuiGraphicsExtractor g, float large, float y0, float y1) {
        float x = (g.guiWidth() - large) / 2;
        ChatComponent chat = mc.gui.hud.getChat();
        ChatAcces a = (ChatAcces) chat;
        double e = a.scresizer$echelle();
        int lignes = 0, tic = mc.gui.hud.getGuiTicks();
        for (var l : a.scresizer$lignes()) {
            if (tic - l.addedTime() >= CHAT) break;
            lignes++;
        }
        double haut = Math.min(lignes * a.scresizer$ligne() * e, ChatComponent.getHeight(mc.options.chatHeightUnfocused().get())), bas = g.guiHeight() - 40, droite = a.scresizer$large() + 12 * e + 4;
        if (lignes == 0 || y1 <= bas - haut || y0 >= bas || x >= droite) return x;
        return (float) Math.max(0, Math.min(droite, g.guiWidth() - large - 2));
    }
}
