package fr.scaddons.creatif.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.client.ship.ShipCameraFrame;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.attach.ShipAttachable;
import fr.scaddons.creatif.SupprimerVaisseau;
import fr.scaddons.creatif.plans.PlansPayloads;
import fr.scaddons.creatif.plans.PlansServeur;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * CTRL + clic droit sur un vaisseau, Blueprint créatif en main : le serveur ne connaît pas CTRL, c'est donc le client qui demande.
 * Plan vierge : Maj + clic droit fait la même chose (0.9.4). Plan chargé : Maj reste « tourner / décharger ».
 * Passe avant le clic de SpaceCraft, sinon viser un siège ou une porte l'utiliserait.
 */
public final class SuppressionClient {
    private SuppressionClient() {}

    /** Bouton déjà enfoncé au tick d'avant : le jeu reclique tout seul, ce n'est pas un nouvel appui. */
    private static boolean tenu;
    /** L'appui en cours a servi à supprimer : plus aucun effet jusqu'au relâchement (sinon le plan se poserait). */
    private static boolean consomme;

    /** Après un plan chargé en main, Maj ne supprime rien pendant ce délai (ticks) : qui tournait ou déchargeait son plan ne doit pas perdre un vaisseau. */
    private static final int APRES_PLAN_CHARGE = 20;
    private static int depuisPlanCharge = APRES_PLAN_CHARGE;

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            tenu = mc.options.keyUse.isDown();
            if (!tenu) consomme = false;
            if (mc.player != null && charge(mc.player.getMainHandItem())) depuisPlanCharge = 0;
            else if (depuisPlanCharge < APRES_PLAN_CHARGE) depuisPlanCharge++;
        });
    }

    /** Appelé avant chaque clic droit du jeu. Plan chargé + Maj = « tourner / décharger », même si CTRL est aussi enfoncé. Vrai = clic pris ici, ni SpaceCraft ni Minecraft ne le voient. */
    public static boolean clic(Minecraft mc) {
        if (consomme) return true;   // le jeu peut appeler deux fois dans le même tick (nouvel appui, puis bouton tenu)
        LocalPlayer p = mc.player;
        if (p == null || p.isPassenger() || !PlansServeur.estPlanCreatif(p.getMainHandItem()) || !geste(mc, p)) return false;
        Vec3 oeil = ShipAttachable.isAttached(p) ? ShipCameraFrame.eyePosition(p, 1.0F, p.getEyeHeight()) : null;
        ShipRaycast.Hit hit = SupprimerVaisseau.vise(p, oeil == null ? p.getEyePosition() : oeil);
        if (hit == null) return false;
        boolean vierge = !charge(p.getMainHandItem());
        if (tenu) {
            // Appui commencé avant (par exemple celui qui vient de décharger le plan) : il ne supprime rien, et le plan vierge n'ouvre rien.
            consomme = vierge;
            return true;
        }
        consomme = true;
        if (vierge && p.isShiftKeyDown() && depuisPlanCharge < APRES_PLAN_CHARGE) {
            p.sendOverlayMessage(Component.translatable("message.sc_creatif.ship.just_unloaded").withStyle(ChatFormatting.RED));
            return true;
        }
        if (p.isSprinting()) {
            // CTRL est aussi la touche pour courir : un clic en pleine course ne doit pas effacer un vaisseau.
            p.sendOverlayMessage(Component.translatable("message.sc_creatif.ship.sprinting").withStyle(ChatFormatting.RED));
            return true;
        }
        int id = hit.ship().getId();
        ClientPlayNetworking.send(p.isShiftKeyDown() ? new PlansPayloads.SupprimerMaj(id) : new PlansPayloads.Supprimer(id));
        p.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    /** Plan chargé : CTRL sans Maj. Plan vierge : Maj ou CTRL. Seulement si le serveur connaît le geste. */
    private static boolean geste(Minecraft mc, LocalPlayer p) {
        if (p.isShiftKeyDown()) return !charge(p.getMainHandItem()) && ClientPlayNetworking.canSend(PlansPayloads.SupprimerMaj.TYPE);
        return ctrl(mc) && ClientPlayNetworking.canSend(PlansPayloads.Supprimer.TYPE);
    }

    private static boolean charge(ItemStack s) {
        return PlansServeur.estPlanCreatif(s) && BlueprintItem.ref(s) != null;
    }

    private static boolean ctrl(Minecraft mc) {
        return InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_LCONTROL)
            || InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_RCONTROL);
    }
}
