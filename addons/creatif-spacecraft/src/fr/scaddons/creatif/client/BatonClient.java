package fr.scaddons.creatif.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;
import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.client.ship.ShipCameraFrame;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.attach.ShipAttachable;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.SupprimerVaisseau;
import fr.scaddons.creatif.baton.BatonPayloads;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

/**
 * Commandes du bâton à vaisseaux. Le client n'envoie que des gestes, le serveur décide de tout.
 * Les crans de molette et les touches sont additionnés et partent en fin de tick : un paquet par sorte de geste au plus.
 */
public final class BatonClient {
    private BatonClient() {}

    /** Clic gauche plus court : figer. Tenu jusque-là en portant : lancer. */
    private static final int TICKS_CHARGE = 10, DEBUT_CHARGE = 3;

    /** Un porteur, vu d'ici ; {@code debut} et {@code charge} en ms ({@code charge} 0 : il ne charge pas). */
    static final class Porteur {
        BatonPayloads.Etat etat;
        long debut, charge;
        /** Ce que la lentille et le point de prise éclairent, et la source près de la coque (repère du vaisseau). */
        final Eclairage lentille = new Eclairage(3.5F), prise = new Eclairage(4.0F);
        org.joml.Vector3f lampe;
    }

    /** Fin de transport à montrer : éclair au point de prise. */
    record Eclair(BatonPayloads.Etat etat, long debut) {}

    /** Qui porte quoi, par identifiant de joueur : tenu à jour par le serveur, pour les commandes et pour le rayon. */
    static final Map<Integer, Porteur> PORTES = new HashMap<>();
    /** Pinces qui se referment (ms de la fin), et éclairs en cours : vides au repos. */
    private static final Map<Integer, Long> FINS = new HashMap<>();
    static final List<Eclair> ECLAIRS = new ArrayList<>();
    static final int OUVRIR = 220, FERMER = 300, ECLAIR = 450;
    /** Ticks de clic gauche tenus en portant ; 0 : pas en cours. */
    private static int maintien;
    /** Bouton déjà servi : rien d'autre jusqu'au relâchement (le jeu reclique tout seul tant qu'il est tenu). */
    private static boolean droitServi, gaucheServi;
    private static int distance, lacet, horloge;

    private static final KeyMapping[] TOUCHES = {ModKeyMappings.ROTATE_YAW_PLUS, ModKeyMappings.ROTATE_YAW_MINUS,
        ModKeyMappings.ROTATE_PITCH_PLUS, ModKeyMappings.ROTATE_PITCH_MINUS,
        ModKeyMappings.ROTATE_ROLL_PLUS, ModKeyMappings.ROTATE_ROLL_MINUS, ModKeyMappings.ROTATE_AUTO};
    private static final int REPETITION = 5;
    private static final boolean[] BAISSEE = new boolean[TOUCHES.length];
    private static final int[] DERNIER = new int[TOUCHES.length];

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(BatonPayloads.Etat.TYPE, (e, ctx) -> recevoir(ctx.client(), e));
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(() -> {
            PORTES.clear();
            FINS.clear();
            ECLAIRS.clear();
            distance = lacet = maintien = 0;
        }));
        ClientTickEvents.START_CLIENT_TICK.register(BatonClient::touches);
        ClientTickEvents.END_CLIENT_TICK.register(BatonClient::tick);
        BatonRendu.init();
    }

    private static void recevoir(Minecraft mc, BatonPayloads.Etat e) {
        long t = Util.getMillis();
        if (e.porte()) {
            Porteur p = PORTES.get(e.joueur());
            if (p == null || p.etat.vaisseau() != e.vaisseau()) {
                PORTES.put(e.joueur(), p = new Porteur());
                p.debut = t;
                FINS.remove(e.joueur());
                if (mc.level != null && mc.level.getEntity(e.joueur()) instanceof Player joueur) mc.getSoundManager().play(new BatonSon(joueur, p));
            }
            p.charge = e.phase() != BatonPayloads.CHARGE ? 0 : p.charge == 0 ? t : p.charge;
            p.etat = e;
            return;
        }
        if (PORTES.remove(e.joueur()) != null) FINS.put(e.joueur(), t);
        if (e.phase() == BatonPayloads.FIGE || e.phase() == BatonPayloads.LANCE) ECLAIRS.add(new Eclair(e, t));
    }

    /** Ouverture des pinces de ce joueur, de 0 (repos) à 1. */
    static float ouverture(int joueur) {
        Porteur p = PORTES.get(joueur);
        if (p != null) return lisse((Util.getMillis() - p.debut) / (float) OUVRIR);
        Long fin = FINS.isEmpty() ? null : FINS.get(joueur);
        return fin == null ? 0.0F : 1.0F - lisse((Util.getMillis() - fin) / (float) FERMER);
    }

    /** Avancée de la charge du lancer, de 0 à 1. */
    static float charge(Porteur p) {
        return p.charge == 0 ? 0.0F : Math.min(1.0F, (Util.getMillis() - p.charge) / ((TICKS_CHARGE - DEBUT_CHARGE) * 50.0F));
    }

    static float lisse(float x) {
        x = Math.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    private static void tick(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) droitServi = false;
        if (!FINS.isEmpty() || !ECLAIRS.isEmpty()) {
            long t = Util.getMillis();
            FINS.values().removeIf(d -> t - d > FERMER);
            ECLAIRS.removeIf(e -> t - e.debut > ECLAIR);
        }
        boolean gauche = gaucheTenu(mc);
        if (!gauche) gaucheServi = false;
        if (!porte(mc)) {
            distance = lacet = maintien = 0;
            return;
        }
        // Un écran relâche tous les boutons : le vaisseau reste où il est, figé, au lieu de descendre.
        if (mc.gui.screen() != null) {
            maintien = 0;
            envoyer(BatonPayloads.FIGER, 1);
            return;
        }
        if (maintien > 0) {
            if (!gauche) {
                maintien = 0;
                envoyer(BatonPayloads.FIGER, 1);
                return;
            }
            if (++maintien == DEBUT_CHARGE) envoyer(BatonPayloads.CHARGER, 1);
            if (maintien > TICKS_CHARGE) {
                maintien = 0;
                envoyer(BatonPayloads.LANCER, 1);
                return;
            }
        } else if (!mc.options.keyUse.isDown()) {
            envoyer(BatonPayloads.POSER, 1);
            return;
        }
        envoyer(BatonPayloads.DISTANCE, distance);
        envoyer(BatonPayloads.LACET, lacet);
        distance = lacet = 0;
    }

    /** Bouton vraiment tenu : avec l'option « attaquer : basculer », la touche du jeu reste enfoncée après un seul clic. */
    private static boolean gaucheTenu(Minecraft mc) {
        return mc.options.toggleAttack().get() ? mc.mouseHandler.isLeftPressed() : mc.options.keyAttack.isDown();
    }

    /** En début de tick : SpaceCraft vide ces mêmes touches en fin de tick, même quand elles ne lui servent pas. */
    private static void touches(Minecraft mc) {
        if (!porte(mc) || mc.gui.screen() != null) return;
        horloge++;
        lacet += pas(0) - pas(1);
        envoyer(BatonPayloads.TANGAGE, pas(2) - pas(3));
        envoyer(BatonPayloads.ROULIS, pas(4) - pas(5));
        envoyer(BatonPayloads.A_PLAT, pas(6));
    }

    /** Bâton en main et serveur qui le connaît. */
    public static boolean enMain(Minecraft mc) {
        LocalPlayer p = mc.player;
        return p != null && Creatif.estBaton(p.getMainHandItem()) && ClientPlayNetworking.canSend(BatonPayloads.Geste.TYPE);
    }

    /** Aucun bâton n'éclaire en ce moment. */
    public static boolean sombre() { return Eclairage.sombre(); }

    /** Lumière du jeu {@code l} relevée par les bâtons proches. */
    public static int eclairer(int l, net.minecraft.world.phys.Vec3 ou) {
        int n = Eclairage.niveau(ou.x, ou.y, ou.z);
        return n > LightCoordsUtil.block(l) ? LightCoordsUtil.withBlock(l, n) : l;
    }

    private static boolean porte(Minecraft mc) {
        return !PORTES.isEmpty() && enMain(mc) && PORTES.containsKey(mc.player.getId());
    }

    /** Vrai : clic pris ici. Sans vaisseau visé, le clic reste au jeu (portes, coffres). */
    public static boolean clicDroit(Minecraft mc) {
        if (!enMain(mc)) return false;
        if (droitServi || porte(mc)) return true;
        int vaisseau = vise(mc.player);
        return vaisseau >= 0 && (droitServi = envoyer(BatonPayloads.PRENDRE, vaisseau, 0));
    }

    public static boolean clicGauche(Minecraft mc) {
        if (!enMain(mc)) return false;
        if (gaucheServi) return true;
        gaucheServi = true;
        if (porte(mc)) {
            maintien = 1;
        } else {
            int vaisseau = vise(mc.player);
            if (vaisseau >= 0) envoyer(BatonPayloads.LIBERER, vaisseau, 0);
        }
        return true;
    }

    /** Vrai : crans pris ici. CTRL + molette tourne, molette seule approche ou éloigne. */
    public static boolean molette(int crans) {
        Minecraft mc = Minecraft.getInstance();
        if (!porte(mc)) return false;
        if (InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_LCONTROL)
            || InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_RCONTROL)) lacet += crans;
        else distance += crans;
        return true;
    }

    private static int vise(LocalPlayer p) {
        ShipRaycast.Hit hit = SupprimerVaisseau.vise(p, ShipAttachable.isAttached(p)
            ? ShipCameraFrame.eyePosition(p, 1.0F, p.getEyeHeight()) : p.getEyePosition());
        return hit == null ? -1 : hit.ship().getId();
    }

    /** Une touche de rotation : un pas à l'appui, puis quatre par seconde si elle reste tenue, comme pour les blocs. */
    private static int pas(int i) {
        int n = 0;
        while (TOUCHES[i].consumeClick()) n++;
        boolean baisse = TOUCHES[i].isDown(), tourne = n > 0 && !BAISSEE[i] || baisse && horloge - DERNIER[i] >= REPETITION;
        BAISSEE[i] = baisse;
        if (!tourne) return 0;
        DERNIER[i] = horloge;
        return 1;
    }

    private static boolean envoyer(int action, int valeur) {
        return valeur != 0 && envoyer(action, -1, valeur);
    }

    private static boolean envoyer(int action, int vaisseau, int valeur) {
        ClientPlayNetworking.send(new BatonPayloads.Geste(action, vaisseau, valeur));
        return true;
    }
}
