package fr.scaddons.creatif.client;

import com.spacecraft.blueprint.BlueprintItem;
import fr.scaddons.creatif.client.apercu.ApercuAllege;
import fr.scaddons.creatif.plans.PlansPayloads;
import fr.scaddons.creatif.plans.PlansServeur;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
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
        // Blocs créatifs (marqués) : modèle d'origine rendu avec les textures violettes.
        // rendu violet : voir mixin BlockStateModelSetMixin (table état → modèle)
        MarquesClient.init();
        ClientPlayNetworking.registerGlobalReceiver(PlansPayloads.Ouvrir.TYPE, (payload, ctx) -> {
            if (ctx.client().gui.screen() == null) ctx.client().gui.setScreen(new PlansScreen());
        });
        SuppressionClient.init();
        BatonClient.init();
        fr.scaddons.creatif.client.depanneur.DepanneurClient.init();
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(ApercuAllege::vider));
        ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> infobulle(stack, lines));
        ClientPlayNetworking.registerGlobalReceiver(PlansPayloads.Nommer.TYPE, (payload, ctx) -> nommer(ctx.client(), payload));
    }

    /**
     * Lignes écrites en français dans l'objet (Creatif.planCreatif) et leur traduction. La description est refaite à l'affichage :
     * les Blueprints déjà dans les sacs l'ont aussi.
     */
    private static final Map<String, String> DESCRIPTION = Map.of(
        "Écris un plan dessus", "write",
        "Clic droit : les blocs", "place",
        "Maj + clic droit : tourner", "rotate",
        "Clic droit dans le vide", "library");

    /** Blueprint créatif : seulement les gestes possibles avec ce plan (vierge ou chargé), et seulement ceux que le serveur connaît. */
    private static void infobulle(ItemStack stack, List<Component> lines) {
        if (!PlansServeur.estPlanCreatif(stack)) return;
        boolean charge = BlueprintItem.ref(stack) != null;
        int at = lines.size();
        for (int i = 0; i < lines.size(); i++) {
            String texte = lines.get(i).getString();
            for (var e : DESCRIPTION.entrySet()) {
                if (!texte.startsWith(e.getKey())) continue;
                if (!charge && e.getValue().equals("rotate")) {
                    lines.remove(i--);
                } else {
                    String cle = !charge && e.getValue().equals("place") ? "capture" : e.getValue();
                    lines.set(i, Component.translatable("tooltip.sc_creatif.plan." + cle).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                }
                at = i + 1;
                break;
            }
        }
        if (charge && ClientPlayNetworking.canSend(PlansPayloads.Decharger.TYPE))
            lines.add(at++, Component.translatable("tooltip.sc_creatif.plan.unload").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        if (ClientPlayNetworking.canSend(PlansPayloads.Supprimer.TYPE)) {
            // Deux lignes : Minecraft ne coupe pas une infobulle trop large, sa fin sortirait de l'écran.
            lines.add(at++, Component.translatable(charge || !ClientPlayNetworking.canSend(PlansPayloads.SupprimerMaj.TYPE) ? "tooltip.sc_creatif.plan.delete_ship" : "tooltip.sc_creatif.plan.delete_ship_blank")
                .withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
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
