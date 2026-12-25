package fr.scaddons.robotprinter;

import com.spacecraft.blueprint.BlueprintAccess;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintIds;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.blueprint.BlueprintRef;
import com.spacecraft.blueprint.BlueprintResolver;
import com.spacecraft.blueprint.BlueprintSettings;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;

/** Ce que le client peut demander. Rien n'est cru : menu ouvert, distance, droits et débit sont revérifiés ici. */
final class Reseau {
    private static final int ENTRE_PLANS = 20, ENTRE_GESTES_LOURDS = 5, DECODAGES_MAX = 4;
    private static final Map<UUID, Integer> DERNIER_PLAN = new HashMap<>(), DERNIER_LOURD = new HashMap<>();
    private static final Set<UUID> EN_COURS = new HashSet<>();
    private static final AtomicInteger DECODAGES = new AtomicInteger();

    private Reseau() {}

    static void initialiser() {
        PayloadTypeRegistry.clientboundPlay().register(EtatPayload.TYPE, EtatPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ActionPayload.TYPE, ActionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().registerLarge(PlanPayload.TYPE, PlanPayload.CODEC, PlanPayload.OCTETS_MAX + 16);
        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE, (p, c) -> geste(c.player(), p));
        PayloadTypeRegistry.serverboundPlay().register(NomPayload.TYPE, NomPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(NomPayload.TYPE, (p, c) -> {
            StationMenu m = menu(c.player(), p.menu());
            if (m != null && !tropVite(DERNIER_LOURD, c.player(), ENTRE_GESTES_LOURDS)) m.station().nommer(p.numero(), p.nom());
        });
        PayloadTypeRegistry.clientboundPlay().register(Etat2Payload.TYPE, Etat2Payload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Action2Payload.TYPE, Action2Payload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Action2Payload.TYPE, (p, c) -> geste2(c.player(), p));
        ServerPlayNetworking.registerGlobalReceiver(PlanPayload.TYPE, (p, c) -> plan(c.player(), p));
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            DERNIER_PLAN.remove(h.player.getUUID());
            DERNIER_LOURD.remove(h.player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { DERNIER_PLAN.clear(); DERNIER_LOURD.clear(); EN_COURS.clear(); });
    }

    private static StationMenu menu(ServerPlayer joueur, int id) {
        return joueur.containerMenu instanceof StationMenu m && m.containerId == id && m.station() != null && m.station().peutServir(joueur) ? m : null;
    }

    private static boolean tropVite(Map<UUID, Integer> derniers, ServerPlayer joueur, int ecart) {
        int t = joueur.level().getServer().getTickCount();
        Integer avant = derniers.get(joueur.getUUID());
        if (avant != null && t - avant < ecart && t >= avant) return true;
        derniers.put(joueur.getUUID(), t);
        return false;
    }

    static void geste(ServerPlayer joueur, ActionPayload p) {
        StationMenu menu = menu(joueur, p.menu());
        if (menu == null) return;
        boolean leger = switch (p.geste()) { case ANNULER, RECUPERER, COFFRE, PLAN_AUCUN -> true; default -> false; };
        if (!leger && tropVite(DERNIER_LOURD, joueur, ENTRE_GESTES_LOURDS)) return;
        StationBlockEntity s = menu.station();
        Component refus = switch (p.geste()) {
            case PLAN_OBJET -> planObjet(joueur, s, p.a(), p.b() == 1);
            case PLAN_AUCUN -> s.choisir(null, null);
            case DECALER -> { s.deplacer(p.a(), p.b(), p.c()); yield null; }
            case TOURNER -> { s.tourner(p.a()); yield null; }
            case IMPRIMER -> s.imprimer(joueur);
            case ANNULER -> s.annuler(joueur);
            case REPRENDRE -> s.reprendre(joueur);
            case RECUPERER -> { s.recuperer(joueur); yield null; }
            case AMELIORER_ROBOT -> s.ameliorer(joueur, Robot.Type.de(p.a()));
            case AMELIORER_COFFRE -> s.ameliorer(joueur, null);
            case FILE_RETIRER -> { s.retirerDeLaFile(p.a(), p.c()); yield null; }
            case FILE_MONTER -> { s.monterDansLaFile(p.a(), p.c()); yield null; }
            case COFFRE -> { menu.ouvrirCoffre(joueur, p.a()); yield null; }
        };
        menu.dire(refus);
    }

    private static void geste2(ServerPlayer joueur, Action2Payload p) {
        StationMenu menu = menu(joueur, p.menu());
        if (menu == null || tropVite(DERNIER_LOURD, joueur, ENTRE_GESTES_LOURDS)) return;
        StationBlockEntity s = menu.station();
        switch (p.geste()) {
            case Action2Payload.MODULE -> menu.dire(s.fabriquerModule(joueur, p.cible()));
            case Action2Payload.DEPOSER -> menu.dire(s.deposer(joueur));
            case Action2Payload.EXAMINER -> menu.examiner(joueur, id(p.cible()), p.a());
            case Action2Payload.LANCER -> menu.lancer(joueur, id(p.cible()), p.a());
            case Action2Payload.MEMORISER -> menu.memoriser(joueur, id(p.cible()));
            case Action2Payload.FERMER -> menu.oublierExamen();
            default -> {}
        }
    }

    private static UUID id(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return new UUID(0, 0);
        }
    }

    private static Component planObjet(ServerPlayer joueur, StationBlockEntity s, int case_, boolean file) {
        Inventory inv = joueur.getInventory();
        BlueprintRef ref = case_ < 0 || case_ >= inv.getContainerSize() ? null : BlueprintItem.ref(inv.getItem(case_));
        if (ref == null) return Component.translatable("gui.sc_robot_printer.refus.sans_plan");
        BlueprintData plan;
        if (joueur.hasInfiniteMaterials()) {      // en créatif un plan se construit sans rien payer : SpaceCraft filtre alors par propriétaire
            plan = BlueprintAccess.resolve(joueur, BlueprintAccess.isManager(joueur), ref) instanceof BlueprintAccess.Resolution.Found f ? f.data() : null;
            if (plan == null) return Component.translatable("gui.sc_robot_printer.refus.plan_protege");
        } else {
            plan = BlueprintResolver.resolve(joueur.level().getServer(), ref.id()).orElse(null);
            if (plan == null) return Component.translatable("gui.sc_robot_printer.refus.illisible");
        }
        return file ? s.ajouterALaFile(plan, null, joueur) : s.choisir(plan, null);
    }

    static void plan(ServerPlayer joueur, PlanPayload p) {
        StationMenu menu = menu(joueur, p.menu());
        if (menu == null) return;
        UUID qui = joueur.getUUID();
        MinecraftServer serveur = joueur.level().getServer();
        if (menu.station().actif() && !p.file()) { menu.dire(Component.translatable("gui.sc_robot_printer.refus.en_cours")); return; }
        if (EN_COURS.contains(qui) || tropVite(DERNIER_PLAN, joueur, ENTRE_PLANS) || DECODAGES.get() >= DECODAGES_MAX) {
            menu.dire(Component.translatable("gui.sc_robot_printer.refus.trop_vite"));
            return;
        }
        BlueprintSettings.Limits limites = BlueprintSettings.Limits.current();
        EN_COURS.add(qui);
        DECODAGES.incrementAndGet();
        CompletableFuture<BlueprintData> lecture;
        try {
            lecture = CompletableFuture.supplyAsync(() -> {
                try {
                    return BlueprintFiles.decodeTransfer(p.octets(), limites).data().withId(BlueprintIds.uploadId(qui, p.octets()));
                } catch (BlueprintFiles.PlanFileException | RuntimeException e) {
                    return null;
                } finally {
                    DECODAGES.decrementAndGet();
                }
            }, Util.ioPool());
        } catch (RejectedExecutionException e) {
            DECODAGES.decrementAndGet();
            EN_COURS.remove(qui);
            return;
        }
        lecture.whenCompleteAsync((plan, erreur) -> {
            EN_COURS.remove(qui);
            StationMenu encore = joueur.hasDisconnected() ? null : menu(joueur, p.menu());
            if (encore == null) return;
            encore.dire(plan == null ? Component.translatable("gui.sc_robot_printer.refus.illisible") : p.file() ? encore.station().ajouterALaFile(plan, qui, joueur) : encore.station().choisir(plan, qui));
        }, serveur);
    }
}
