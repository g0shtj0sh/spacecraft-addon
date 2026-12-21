package fr.scaddons.creatif.client;

import fr.scaddons.creatif.plans.PlansPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Côté client : interface des plans (bibliothèque ouverte par le serveur au clic droit, nommer une capture). */
public final class CreatifClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Blocs créatifs (marque CREATIF du socle) : modèle d'origine rendu avec les textures violettes.
        // rendu violet : voir mixin BlockStateModelSetMixin (table état → modèle)
        // hologramme du projecteur : blocs créatifs du plan en violet
        fr.scaddons.socle.client.Hologramme.ajouter((state, m) ->
            fr.scaddons.socle.Canal.CREATIF.lire(m) != 0 ? 0xFF000000 | (net.minecraft.world.item.DyeColor.PURPLE.getTextureDiffuseColor() & 0xFFFFFF) : -1);
        ClientPlayNetworking.registerGlobalReceiver(PlansPayloads.Ouvrir.TYPE, (payload, ctx) -> {
            if (ctx.client().gui.screen() == null) ctx.client().gui.setScreen(new PlansScreen());
        });
        ClientPlayNetworking.registerGlobalReceiver(PlansPayloads.Nommer.TYPE, (payload, ctx) -> nommer(ctx.client(), payload));
    }

    /** Un vaisseau est visé avec un Blueprint créatif vierge : demander le nom, puis capturer. */
    private static void nommer(Minecraft mc, PlansPayloads.Nommer payload) {
        if (mc.gui.screen() != null) return;
        String depart = payload.suggestion().isBlank() ? "Vaisseau" : payload.suggestion();
        mc.gui.setScreen(new NomScreen(null,
            Component.translatable("gui.sc_creatif.capture.title"),
            Component.translatable("gui.sc_creatif.capture.hint"),
            depart,
            Component.translatable("gui.sc_creatif.capture.save"),
            nom -> ClientPlayNetworking.send(new PlansPayloads.Capturer(payload.shipId(), nom))));
    }
}
