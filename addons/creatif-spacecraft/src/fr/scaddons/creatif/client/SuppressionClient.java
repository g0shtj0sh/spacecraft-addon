package fr.scaddons.creatif.client;

import com.mojang.blaze3d.platform.InputConstants;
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
import net.minecraft.world.phys.Vec3;

/**
 * CTRL + clic droit sur un vaisseau, Blueprint créatif en main : le serveur ne connaît pas CTRL, c'est donc le client qui demande.
 * Passe avant le clic de SpaceCraft, sinon viser un siège ou une porte l'utiliserait.
 */
public final class SuppressionClient {
    private SuppressionClient() {}

    /** Bouton déjà enfoncé au tick d'avant : le jeu reclique tout seul, ce n'est pas un nouvel appui. */
    private static boolean tenu;
    /** L'appui en cours a servi à supprimer : plus aucun effet jusqu'au relâchement (sinon le plan se poserait). */
    private static boolean consomme;

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            tenu = mc.options.keyUse.isDown();
            if (!tenu) consomme = false;
        });
    }

    /** Appelé avant chaque clic droit du jeu. Avec Maj, c'est le geste « tourner / décharger », même si CTRL est aussi enfoncé. Vrai = clic pris ici, ni SpaceCraft ni Minecraft ne le voient. */
    public static boolean clic(Minecraft mc) {
        if (consomme) return true;   // le jeu peut appeler deux fois dans le même tick (nouvel appui, puis bouton tenu)
        LocalPlayer p = mc.player;
        if (p == null || p.isPassenger() || p.isShiftKeyDown() || !ctrl(mc) || !PlansServeur.estPlanCreatif(p.getMainHandItem())
            || !ClientPlayNetworking.canSend(PlansPayloads.Supprimer.TYPE)) return false;
        Vec3 oeil = ShipAttachable.isAttached(p) ? ShipCameraFrame.eyePosition(p, 1.0F, p.getEyeHeight()) : null;
        ShipRaycast.Hit hit = SupprimerVaisseau.vise(p, oeil == null ? p.getEyePosition() : oeil);
        if (hit == null) return false;
        if (tenu) return true;
        consomme = true;
        if (p.isSprinting()) {
            // CTRL est aussi la touche pour courir : un clic en pleine course ne doit pas effacer un vaisseau.
            p.sendOverlayMessage(Component.translatable("message.sc_creatif.ship.sprinting").withStyle(ChatFormatting.RED));
            return true;
        }
        ClientPlayNetworking.send(new PlansPayloads.Supprimer(hit.ship().getId()));
        p.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    private static boolean ctrl(Minecraft mc) {
        return InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_LCONTROL)
            || InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_RCONTROL);
    }
}
