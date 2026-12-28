package fr.scaddons.upscaler;

import com.mojang.blaze3d.platform.InputConstants;
import fr.scaddons.upscaler.moteur.Accord;
import fr.scaddons.upscaler.moteur.PurescaleConfig;
import fr.scaddons.upscaler.moteur.PurescaleRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class ScUpscaler implements ClientModInitializer {
    private static KeyMapping reglages, bascule;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category categorie = FabricLoader.getInstance().isModLoaded("spacecraft") ? AvecSpaceCraft.categorie() : KeyMapping.Category.MISC;
        // Aucune touche posée d'office : F8, F9 et F10 sont déjà prises dans le pack.
        reglages = touche("reglages", categorie);
        bascule = touche("bascule", categorie);
        ClientTickEvents.END_CLIENT_TICK.register(ScUpscaler::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("sc_upscaler", "images"), (g, temps) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!PurescaleConfig.get().showOverlay || mc.player == null || Comparer.f3(mc)) return;
            int y = 4;
            for (String l : Comparer.compteur(mc.font, g.guiWidth())) {
                g.text(mc.font, l, 4, y, 0xFFFFFFFF, true);
                y += 10;
            }
        });
        ClientCommandRegistrationCallback.EVENT.register((d, contexte) -> d.register(ClientCommands.literal("sc_upscaler")
            .executes(c -> {
                Minecraft mc = Minecraft.getInstance();
                mc.schedule(() -> mc.gui.setScreen(new EcranReglages(null)));
                return 1;
            })
            .then(ClientCommands.literal("etat").executes(c -> {
                c.getSource().sendFeedback(etat());
                c.getSource().sendFeedback(Mesure.rythme());
                c.getSource().sendFeedback(Comparer.ligne());
                return 1;
            }))
            .then(ClientCommands.literal("comparer").executes(c -> {
                Minecraft.getInstance().schedule(Comparer::lancer);
                return 1;
            }))));
    }

    private static KeyMapping touche(String nom, KeyMapping.Category categorie) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sc_upscaler." + nom, InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(), categorie));
    }

    private static void tick(Minecraft mc) {
        Situation.tic(mc);
        Comparer.tic(mc);
        while (reglages.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new EcranReglages(null));
        while (bascule.consumeClick()) {
            Comparer.annuler("reglage");
            PurescaleConfig c = PurescaleConfig.get();
            c.enabled = !c.enabled;
            appliquer();
            if (mc.player != null) mc.player.sendOverlayMessage(etat());
        }
    }

    /** Après chaque changement : réglages écrits, panne oubliée, historique d'images jeté. */
    static void appliquer() {
        PurescaleConfig c = PurescaleConfig.get();
        c.normaliser();
        c.save();
        Accord.oublierPanne();
        PurescaleRenderer.requestReset();
        Mesure.oublier();
    }

    static Component etat() {
        PurescaleConfig c = PurescaleConfig.get();
        if (!c.enabled) return Component.translatable("sc_upscaler.etat.arret", Mesure.affichees());
        Component mode = c.isActive()
            ? Component.translatable("sc_upscaler.etat.taille", Component.translatable("sc_upscaler.mode." + c.mode.name().toLowerCase(java.util.Locale.ROOT)),
                PurescaleRenderer.internalWidth(), PurescaleRenderer.internalHeight(), PurescaleRenderer.outputWidth(), PurescaleRenderer.outputHeight())
            : Component.translatable("sc_upscaler.etat.normal");
        return Mesure.generation() ? Component.translatable("sc_upscaler.etat.generation", mode, Mesure.reelles(), Mesure.affichees())
            : Component.translatable("sc_upscaler.etat.simple", mode, Mesure.reelles());
    }
}
