package fr.scaddons.hud;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.scaddons.hud.client.EditorScreen;
import fr.scaddons.hud.client.ThemeScreen;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * /hud : ouvre le mode édition. Sous-commandes (aussi pour régler sans souris) :
 * theme, reset, accent &lt;hex&gt;, fond &lt;hex&gt; [opacité %], panneau &lt;id&gt; pos x y [échelle] | origine | masquer | afficher,
 * ligne &lt;id&gt; &lt;ligne&gt; on|off, info &lt;id&gt; &lt;info&gt; on|off, enregistrer.
 */
public final class HudCommands {
    private static Screen pending;
    private static boolean closePending;

    private HudCommands() {
    }

    static void register(CommandDispatcher<FabricClientCommandSource> d) {
        d.register(ClientCommands.literal("hud")
            .executes(c -> open(new EditorScreen()))
            .then(ClientCommands.literal("edit").executes(c -> open(new EditorScreen())))
            .then(ClientCommands.literal("theme").executes(c -> open(new ThemeScreen(null))))
            .then(ClientCommands.literal("fermer").executes(c -> {
                closePending = true;
                return 1;
            }))
            .then(ClientCommands.literal("clic").then(ClientCommands.argument("x", IntegerArgumentType.integer())
                .then(ClientCommands.argument("y", IntegerArgumentType.integer()).then(ClientCommands.argument("z", IntegerArgumentType.integer())
                    .executes(HudCommands::clic)))))
            .then(ClientCommands.literal("gui")
                .then(ClientCommands.literal("on").executes(c -> gui(c, true)))
                .then(ClientCommands.literal("off").executes(c -> gui(c, false))))
            .then(ClientCommands.literal("enregistrer").executes(c -> {
                HudConfig.save();
                return ok(c, "enregistré");
            }))
            .then(ClientCommands.literal("reset").executes(c -> {
                HudConfig.set(new HudConfig());
                HudConfig.save();
                c.getSource().sendFeedback(Component.translatable("sc_custom_hud.msg.reset"));
                return 1;
            }))
            .then(ClientCommands.literal("accent").then(ClientCommands.argument("hex", StringArgumentType.word()).executes(c -> {
                int v = Theme.parse(StringArgumentType.getString(c, "hex"));
                if (v < 0) return err(c, "hex invalide");
                HudConfig.get().accent = Theme.hex(v);
                HudConfig.get().applyTheme();
                return ok(c, "accent #" + Theme.hex(v));
            })))
            .then(ClientCommands.literal("fond").then(ClientCommands.argument("hex", StringArgumentType.word())
                .executes(c -> fond(c, -1))
                .then(ClientCommands.argument("opacite", IntegerArgumentType.integer(0, 100))
                    .executes(c -> fond(c, IntegerArgumentType.getInteger(c, "opacite"))))))
            .then(ClientCommands.literal("panneau").then(ClientCommands.argument("id", StringArgumentType.word())
                .then(ClientCommands.literal("pos").then(ClientCommands.argument("x", FloatArgumentType.floatArg())
                    .then(ClientCommands.argument("y", FloatArgumentType.floatArg())
                        .executes(c -> pos(c, -1F))
                        .then(ClientCommands.argument("echelle", FloatArgumentType.floatArg(0.5F, 3F))
                            .executes(c -> pos(c, FloatArgumentType.getFloat(c, "echelle")))))))
                .then(ClientCommands.literal("origine").executes(c -> edit(c, p -> {
                    p.deplace = false;
                    p.absolu = false;
                    p.x = p.y = 0;
                    p.echelle = 1F;
                })))
                .then(ClientCommands.literal("masquer").executes(c -> edit(c, p -> p.masque = true)))
                .then(ClientCommands.literal("afficher").executes(c -> edit(c, p -> p.masque = false)))))
            .then(ClientCommands.literal("ligne").then(ClientCommands.argument("id", StringArgumentType.word())
                .then(ClientCommands.argument("ligne", StringArgumentType.word())
                    .then(ClientCommands.literal("on").executes(c -> edit(c, p -> p.lignesMasquees.remove(StringArgumentType.getString(c, "ligne")))))
                    .then(ClientCommands.literal("off").executes(c -> edit(c, p -> p.lignesMasquees.add(StringArgumentType.getString(c, "ligne"))))))))
            .then(ClientCommands.literal("info").then(ClientCommands.argument("id", StringArgumentType.word())
                .then(ClientCommands.argument("info", StringArgumentType.word())
                    .then(ClientCommands.literal("on").executes(c -> edit(c, p -> {
                        String i = StringArgumentType.getString(c, "info");
                        if (!p.infos.contains(i)) p.infos.add(i);
                    })))
                    .then(ClientCommands.literal("off").executes(c -> edit(c, p -> p.infos.remove(StringArgumentType.getString(c, "info")))))))));
    }

    /** Test sans souris : « clic droit » sur un bloc (ouvre son écran), comme le joueur. */
    private static int clic(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(IntegerArgumentType.getInteger(c, "x"),
            IntegerArgumentType.getInteger(c, "y"), IntegerArgumentType.getInteger(c, "z"));
        if (mc.player == null || mc.gameMode == null) return 0;
        net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(
            net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        var r = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        return ok(c, "clic " + pos.toShortString() + " : " + r);
    }

    /** Comme F1 (pour les tests sans clavier). */
    private static int gui(CommandContext<FabricClientCommandSource> c, boolean shown) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden() == shown) mc.gui.hud.toggle();
        return ok(c, "HUD " + (shown ? "affiché" : "caché"));
    }

    private static int fond(CommandContext<FabricClientCommandSource> c, int percent) {
        int v = Theme.parse(StringArgumentType.getString(c, "hex"));
        if (v < 0) return err(c, "hex invalide");
        HudConfig.get().fond = Theme.hex(v);
        if (percent >= 0) HudConfig.get().opacite = Math.round(percent * 255F / 100F);
        HudConfig.get().applyTheme();
        return ok(c, "fond #" + Theme.hex(v));
    }

    private static int pos(CommandContext<FabricClientCommandSource> c, float scale) {
        float x = FloatArgumentType.getFloat(c, "x"), y = FloatArgumentType.getFloat(c, "y");
        return edit(c, p -> {
            p.deplace = true;
            p.absolu = false;
            p.x = x;
            p.y = y;
            if (scale > 0) p.echelle = scale;
        });
    }

    private static int edit(CommandContext<FabricClientCommandSource> c, Consumer<HudConfig.PanelCfg> f) {
        String id = StringArgumentType.getString(c, "id");
        if (Panels.byId(id) == null && !id.startsWith("infos")) return err(c, "panneau inconnu : " + id);
        if (id.startsWith("infos") && !HudConfig.get().nouveaux.containsKey(id)) HudConfig.get().nouveaux.put(id, "INFOS");
        f.accept(HudConfig.get().panel(id));
        return ok(c, id);
    }

    private static int ok(CommandContext<FabricClientCommandSource> c, String msg) {
        c.getSource().sendFeedback(Component.literal("[SpaceCraft Custom HUD] " + msg));
        return 1;
    }

    private static int err(CommandContext<FabricClientCommandSource> c, String msg) {
        c.getSource().sendError(Component.literal("[SpaceCraft Custom HUD] " + msg));
        return 0;
    }

    private static int open(Screen s) {
        pending = s;
        return 1;
    }

    /** Fichier de commandes pour les tests sans clavier (seulement si config/sc-custom-hud-dev existe). */
    private static final Path DEV = FabricLoader.getInstance().getConfigDir().resolve("sc-custom-hud-dev");
    private static final Path CMDS = FabricLoader.getInstance().getConfigDir().resolve("sc-custom-hud-cmd.txt");
    private static int devTicks;

    static void tick(Minecraft mc) {
        if (closePending) {
            closePending = false;
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
        }
        if (pending != null && mc.gui.screen() == null) {
            mc.gui.setScreen(pending);
            pending = null;
        }
        if (++devTicks % 10 != 0 || mc.player == null || !Files.exists(DEV) || !Files.exists(CMDS)) return;
        try {
            List<String> lines = Files.readAllLines(CMDS, StandardCharsets.UTF_8);
            Files.delete(CMDS);
            var dispatcher = ClientCommands.getActiveDispatcher();
            if (dispatcher == null) return;
            for (String line : lines) {
                String cmd = line.replace("\uFEFF", "").strip();
                if (cmd.isEmpty() || cmd.startsWith("#")) continue;
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                try {
                    dispatcher.execute(cmd, (FabricClientCommandSource) mc.getConnection().getSuggestionsProvider());
                } catch (Exception e) {
                    CustomHud.LOG.warn("[SpaceCraft Custom HUD] commande de test « {} » : {}", cmd, e.getMessage());
                }
            }
        } catch (Exception e) {
            CustomHud.LOG.warn("[SpaceCraft Custom HUD] fichier de test : {}", e.toString());
        }
    }
}
