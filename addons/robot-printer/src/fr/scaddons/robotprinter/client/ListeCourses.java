package fr.scaddons.robotprinter.client;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.spacecraft.client.hud.ModHud;
import fr.scaddons.robotprinter.EtatPayload;
import fr.scaddons.robotprinter.Phase;
import fr.scaddons.robotprinter.RobotPrinterMod;
import fr.scaddons.robotprinter.StationBlockEntity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * La liste de courses épinglée à l'écran. Tout reste chez le joueur : la station a donné le prix et ce qu'elle contenait, la liste recompte
 * l'inventaire du joueur ici. Gardée d'une session à l'autre, par monde ou serveur.
 */
final class ListeCourses {
    /** station : ce qu'il y avait dans la station la dernière fois que son écran a été ouvert. */
    record Ligne(String objet, int besoin, int station) {}
    /** id : celui du plan, deux plans peuvent avoir le même nom. */
    record Liste(String plan, String id, List<Ligne> lignes) {}
    private record Manque(ItemStack pile, String nom, int combien) {}

    private static final int LARGEUR = 150, LIGNES = 8, PANNEAU = 0xE6071228, BORD = 0xFF24407A, ORANGE = 0xFFF0A12A, ENCRE = 0xFF04112A, TEXTE = 0xFFE8EEF8, TEXTE2 = 0xFFA3B4D4, ROUGE = 0xFFFF7A70, VERT = 0xFF5EE3B0;
    private static final Gson GSON = new Gson();
    private static final Path FICHIER = FabricLoader.getInstance().getConfigDir().resolve("sc_robot_printer_listes.json");

    /** Une liste par monde ou serveur. */
    private static Map<String, Liste> toutes = new HashMap<>();
    private static @Nullable String monde;
    private static List<Manque> manques = List.of();
    private static int total, attente;

    private ListeCourses() {}

    /** Forme du fichier, pour que Gson sache quoi lire. */
    private static final class Contenu {
        Map<String, Liste> listes = new HashMap<>();
    }

    static void initialiser() {
        try {
            if (Files.exists(FICHIER) && GSON.fromJson(Files.readString(FICHIER), Contenu.class) instanceof Contenu c && c.listes != null) toutes = new HashMap<>(c.listes);
        } catch (IOException | JsonParseException e) {
            RobotPrinterMod.LOG.warn("Liste de courses illisible, oubliée : {}", e.toString());
        }
        toutes.values().removeIf(l -> l == null || l.lignes == null || l.plan == null);
        ClientPlayConnectionEvents.JOIN.register((h, s, mc) -> { monde = nomDuMonde(mc); attente = 0; });
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> { monde = null; manques = List.of(); });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (--attente > 0) return;
            attente = 5;
            compter(mc);
        });
        HudElementRegistry.addLast(RobotPrinterMod.id("liste"), (g, temps) -> dessiner(g));
    }

    private static @Nullable String nomDuMonde(Minecraft mc) {
        if (mc.getSingleplayerServer() != null) return "solo:" + mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        return mc.getCurrentServer() == null ? null : "serveur:" + mc.getCurrentServer().ip;
    }

    private static @Nullable Liste liste() {
        return monde == null ? null : toutes.get(monde);
    }

    static boolean epinglee(EtatPayload e) {
        return liste() != null && e.plan().isPresent() && e.plan().get().id().toString().equals(liste().id);
    }

    static void basculer(EtatPayload e) {
        if (monde == null || e.plan().isEmpty()) return;
        if (epinglee(e)) toutes.remove(monde);
        else toutes.put(monde, de(e));
        attente = 0;
        ecrire();
    }

    private static Liste de(EtatPayload e) {
        return new Liste(e.plan().get().nom(), e.plan().get().id().toString(), e.cout().stream().map(l -> new Ligne(BuiltInRegistries.ITEM.getKey(l.item()).toString(), l.besoin(), l.station())).toList());
    }

    /** L'écran de la station est ouvert : la liste se met à jour, et disparaît quand l'impression est lancée. */
    static void suivre(EtatPayload e) {
        if (monde == null || !epinglee(e)) return;
        if (e.phase() == Phase.IMPRESSION) toutes.remove(monde);
        // en pause, le coût reçu est ce que la station détient déjà : rien à rapporter pour lui
        else if (e.phase() == Phase.MANQUE || e.phase() == Phase.BLOQUE || e.phase() == Phase.ATTENTE || e.phase() == Phase.ASSEMBLAGE_REFUSE || e.cout().isEmpty() || de(e).equals(liste())) return;
        else toutes.put(monde, de(e));
        attente = 0;
        ecrire();
    }

    private static void ecrire() {
        Contenu c = new Contenu();
        c.listes = toutes;
        try {
            Files.writeString(FICHIER, GSON.toJson(c));
        } catch (IOException e) {
            RobotPrinterMod.LOG.warn("Liste de courses pas enregistrée : {}", e.toString());
        }
    }

    private static void compter(Minecraft mc) {
        Liste l = liste();
        if (l == null || mc.player == null) { manques = List.of(); total = 0; return; }
        Map<Item, Integer> a = new HashMap<>();
        Inventory inv = mc.player.getInventory();
        for (ItemStack s : inv.getNonEquipmentItems()) a.merge(s.getItem(), StationBlockEntity.depensable(s) ? s.getCount() : 0, Integer::sum);
        ItemStack main2 = mc.player.getOffhandItem();
        a.merge(main2.getItem(), StationBlockEntity.depensable(main2) ? main2.getCount() : 0, Integer::sum);
        List<Manque> m = new ArrayList<>();
        total = 0;
        for (Ligne x : l.lignes) {
            Identifier id = Identifier.tryParse(x.objet);
            Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
            if (item == Items.AIR) continue;
            total++;
            int n = x.besoin - x.station - a.getOrDefault(item, 0);
            if (n > 0) m.add(new Manque(new ItemStack(item), new ItemStack(item).getHoverName().getString(), n));
        }
        manques = m;
    }

    private static String court(Font f, String s, int place) {
        return f.width(s) <= place ? s : f.plainSubstrByWidth(s, place - f.width("...")).stripTrailing() + "...";
    }

    private static void dessiner(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        Liste l = liste();
        if (l == null || mc.player == null || total == 0 || ModHud.hidden() || mc.getDebugOverlay().showDebugScreen()) return;
        Font f = mc.font;
        int lignes = Math.min(LIGNES, manques.size()), h = 15 + Math.max(1, lignes) * 13 + (manques.size() > LIGNES ? 11 : 0) + 26;
        int x = g.guiWidth() - LARGEUR - 4, y = 4;
        // les effets de potion s'affichent en haut à droite : on se met dessous
        if (mc.player.getActiveEffects().stream().anyMatch(e -> e.showIcon())) y += mc.player.getActiveEffects().stream().anyMatch(e -> e.showIcon() && !e.getEffect().value().isBeneficial()) ? 52 : 26;
        g.fill(x - 1, y - 1, x + LARGEUR + 1, y + h + 1, BORD);
        g.fill(x, y, x + LARGEUR, y + h, PANNEAU);
        g.fill(x, y, x + LARGEUR, y + 12, ORANGE);
        Component titre = Component.translatable(manques.isEmpty() ? "gui.sc_robot_printer.liste.complete" : "gui.sc_robot_printer.liste.manque");
        g.text(f, titre, x + LARGEUR - 3 - f.width(titre), y + 2, ENCRE, false);
        g.text(f, court(f, l.plan, LARGEUR - 10 - f.width(titre)), x + 3, y + 2, ENCRE, false);
        int ly = y + 15;
        for (Manque m : manques.subList(0, lignes)) {
            g.pose().pushMatrix();
            g.pose().translate(x + 3, ly - 1);
            g.pose().scale(0.7F, 0.7F);
            g.fakeItem(m.pile, 0, 0);
            g.pose().popMatrix();
            String n = String.valueOf(m.combien);
            g.text(f, n, x + LARGEUR - 3 - f.width(n), ly + 1, ROUGE, false);
            g.text(f, court(f, m.nom, LARGEUR - 24 - f.width(n)), x + 17, ly + 1, TEXTE, false);
            ly += 13;
        }
        if (manques.isEmpty()) { g.text(f, Component.translatable("gui.sc_robot_printer.liste.va_imprimer"), x + 3, ly + 1, VERT, false); ly += 13; }
        if (manques.size() > LIGNES) { g.text(f, Component.translatable("gui.sc_robot_printer.liste.autres", manques.size() - LIGNES), x + 3, ly, TEXTE, false); ly += 11; }
        g.text(f, Component.translatable("gui.sc_robot_printer.liste.prets", total - manques.size(), total), x + 33, ly + 4, VERT, false);
        g.text(f, Component.translatable("gui.sc_robot_printer.liste.direct"), x + 33, ly + 14, TEXTE2, false);
        g.fill(x + 3, ly, x + LARGEUR - 3, ly + 1, BORD);
        g.fill(x + 3, ly + 4, x + 31, ly + 24, BORD);
        g.fill(x + 4, ly + 5, x + 30, ly + 23, ENCRE);
        StationScreen.ecranDeRobot(g, x + 5, ly + 6, manques.isEmpty() ? "content" : "triste", 0);
    }
}
