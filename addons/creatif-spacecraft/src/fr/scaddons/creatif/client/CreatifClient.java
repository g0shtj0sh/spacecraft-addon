package fr.scaddons.creatif.client;

import com.spacecraft.blueprint.BlueprintItem;
import fr.scaddons.creatif.plans.PlansPayloads;
import fr.scaddons.creatif.plans.PlansServeur;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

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
        SuppressionClient.init();
        ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> infobulle(stack, lines));
        ClientPlayNetworking.registerGlobalReceiver(PlansPayloads.Nommer.TYPE, (payload, ctx) -> nommer(ctx.client(), payload));
    }

    /**
     * Blueprint créatif : une ligne par geste (décharger, supprimer un vaisseau), juste après celle de la rotation. Ajoutée à l'affichage (et pas dans la
     * description de l'objet) : les Blueprints déjà dans les sacs l'ont aussi, et seulement si le serveur connaît le geste.
     */
    private static void infobulle(ItemStack stack, List<Component> lines) {
        if (!PlansServeur.estPlanCreatif(stack)) return;
        int at = lines.size();
        for (int i = 0; i < lines.size(); i++) if (lines.get(i).getString().startsWith("Maj + clic droit")) at = i + 1;
        if (BlueprintItem.ref(stack) != null && ClientPlayNetworking.canSend(PlansPayloads.Decharger.TYPE))
            lines.add(at++, Component.translatable("tooltip.sc_creatif.plan.unload").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        if (ClientPlayNetworking.canSend(PlansPayloads.Supprimer.TYPE)) {
            // Deux lignes : Minecraft ne coupe pas une infobulle trop large, sa fin sortirait de l'écran.
            lines.add(at++, Component.translatable("tooltip.sc_creatif.plan.delete_ship").withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
            lines.add(at, Component.translatable("tooltip.sc_creatif.plan.delete_ship_warning").withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
        }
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
