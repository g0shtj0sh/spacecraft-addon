package fr.scaddons.creatif.plans;

import com.spacecraft.blueprint.BlueprintCapture;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintIds;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.blueprint.BlueprintRef;
import com.spacecraft.blueprint.BlueprintTransfer;
import com.spacecraft.blueprint.UploadedBlueprints;
import com.spacecraft.network.payload.BlueprintSavePayload;
import com.spacecraft.registry.ModItems;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.PlanCreatif;
import java.io.IOException;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

/** Côté serveur de l'interface des plans : clic droit avec un Blueprint créatif vierge, capture nommée. */
public final class PlansServeur {
    private PlansServeur() {}

    /** Distance max entre le joueur et le vaisseau qu'il capture (le nom se tape pendant que le jeu tourne). */
    private static final double PORTEE = 24.0;

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(PlansPayloads.Supprimer.TYPE,
            (payload, ctx) -> fr.scaddons.creatif.SupprimerVaisseau.demande(ctx.player(), payload.shipId(), false));
        ServerPlayNetworking.registerGlobalReceiver(PlansPayloads.SupprimerMaj.TYPE,
            (payload, ctx) -> fr.scaddons.creatif.SupprimerVaisseau.demande(ctx.player(), payload.shipId(), true));
        ServerPlayNetworking.registerGlobalReceiver(PlansPayloads.Capturer.TYPE, (payload, ctx) -> capturer(ctx.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(PlansPayloads.Decharger.TYPE, (payload, ctx) -> decharger(ctx.player(), payload));
    }

    /** Bouton « Décharger » : seulement le Blueprint créatif de la main principale, et seulement le plan vu par le joueur. */
    private static void decharger(ServerPlayer p, PlansPayloads.Decharger req) {
        ItemStack s = p.getMainHandItem();
        BlueprintRef ref = BlueprintItem.ref(s);
        if (!estPlanCreatif(s) || ref == null || !ref.id().equals(req.plan())) return;
        if (!Creatif.allowed(p)) {
            p.sendOverlayMessage(Creatif.refusal());
            return;
        }
        PlanCreatif.decharger(p, s);
    }

    /** Blueprint créatif (vierge ou écrit) : l'objet Plan de SpaceCraft marqué sc_creatif. */
    public static boolean estPlanCreatif(ItemStack s) {
        return s.is(ModItems.BLUEPRINT) && Creatif.is(s);
    }

    /**
     * Appelé au début de BlueprintItem.use (mixin) côté serveur, pour un Blueprint créatif VIERGE :
     * vaisseau visé = demander un nom au client ; rien de visé = ouvrir la bibliothèque.
     * Renvoie null pour laisser SpaceCraft faire (client sans l'addon, joueur non autorisé).
     */
    public static InteractionResult clicVierge(ServerPlayer p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (!estPlanCreatif(s) || BlueprintItem.ref(s) != null || !Creatif.allowed(p)) return null;
        if (PlanCreatif.appuiDeDecharge(p)) return InteractionResult.SUCCESS_SERVER;
        if (!ServerPlayNetworking.canSend(p, PlansPayloads.Nommer.TYPE)) return null;
        Optional<ShipEntity> ship = BlueprintCapture.targetedShip(p.level(), p);
        if (ship.isPresent()) {
            Component nom = ship.get().getCustomName();
            ServerPlayNetworking.send(p, new PlansPayloads.Nommer(ship.get().getId(), nom == null ? "" : nom.getString()));
        } else {
            ServerPlayNetworking.send(p, new PlansPayloads.Ouvrir());
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Capture le vaisseau sous le nom choisi et l'écrit dans le Blueprint créatif en main. */
    private static void capturer(ServerPlayer p, PlansPayloads.Capturer req) {
        InteractionHand hand = InteractionHand.MAIN_HAND;
        ItemStack s = p.getItemInHand(hand);
        if (!estPlanCreatif(s) || !Creatif.allowed(p)) return;
        ShipEntity ship = ShipManager.get(p.level()).byId(req.shipId());
        if (ship == null || ship.distanceToSqr(p) > PORTEE * PORTEE) {
            p.sendOverlayMessage(Component.translatable("message.sc_creatif.plans.ship_gone").withStyle(ChatFormatting.RED));
            return;
        }
        String name = req.name().isBlank() ? null : req.name().strip();

        if (BlueprintCapture.sharesFolder(p)) {
            // Solo (ou hôte LAN) : le serveur écrit directement dans le dossier blueprints du PC.
            BlueprintCapture.Result r = BlueprintCapture.capture(p, ship, name);
            r.notes().forEach(p::sendSystemMessage);
            p.sendOverlayMessage(r.message());
            if (r.saved() != null) BlueprintItem.write(p, hand, s, BlueprintRef.of(r.saved()));
            return;
        }

        // Multijoueur : le fichier part sur le PC du joueur (comme la capture de SpaceCraft), et une copie
        // est gardée sur le serveur (même chemin qu'un plan envoyé) pour que le plan en main soit utilisable tout de suite.
        BlueprintCapture.Prepared prepared = BlueprintCapture.prepare(p, ship, name);
        BlueprintData data = prepared.data();
        if (data == null) {
            p.sendOverlayMessage(prepared.refusal());
            return;
        }
        prepared.notes().forEach(p::sendSystemMessage);
        BlueprintTransfer.sendToClient(p, BlueprintSavePayload.Reason.CAPTURE, data);
        try {
            byte[] bytes = BlueprintFiles.encodeTransfer(data);
            BlueprintData stored = data.withId(BlueprintIds.uploadId(p.getUUID(), bytes));
            var result = UploadedBlueprints.get(p.level().getServer()).store(p.getUUID(), stored, BlueprintFiles.encodeTransfer(stored));
            if (result instanceof UploadedBlueprints.StoreResult.Refused) {
                p.sendOverlayMessage(Component.translatable("message.sc_creatif.plans.saved_pc_only", data.name()));
                return;
            }
            BlueprintItem.write(p, hand, s, BlueprintRef.of(stored.info()));
            p.sendOverlayMessage(Component.translatable("message.sc_creatif.plans.captured", data.name(), data.totalBlockCount()));
        } catch (IOException e) {
            p.sendOverlayMessage(Component.translatable("message.sc_creatif.plans.saved_pc_only", data.name()));
        }
    }
}
