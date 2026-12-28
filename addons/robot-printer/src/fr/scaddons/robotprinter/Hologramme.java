package fr.scaddons.robotprinter;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.blueprint.ProjectionLayers;
import com.spacecraft.network.payload.BlueprintContentsPayload;
import com.spacecraft.network.payload.ProjectionPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * L'hologramme de SpaceCraft, montré par ses propres paquets. La station n'est pas inscrite parmi les projecteurs : une soudeuse ne peut donc pas
 * construire cet hologramme à la place des robots.
 */
final class Hologramme {
    private record Montre(BlueprintData plan, BlueprintTransform transform) {}

    /** Aucune partie mobile du plan n'est montrée : les robots ne bâtissent que la grille principale. */
    private static final int SANS_PARTIES = -1;
    /** Un plan (jusqu'à plusieurs centaines de Ko) par joueur et par seconde, toutes stations confondues. */
    private static final Map<UUID, Integer> DERNIER_PLAN = new HashMap<>();

    private final StationBlockEntity station;
    private final Map<ServerPlayer, Montre> vus = new HashMap<>();
    private BlockPos pos = BlockPos.ZERO;
    private Identifier dimension;

    Hologramme(StationBlockEntity station) {
        this.station = station;
    }

    void tick(ServerLevel monde, long t) {
        if (t % 5 != 0) return;
        Chantier c = station.montreHologramme() && !station.isHosted() ? station.chantier() : null;
        if (c == null) { fermer(); return; }
        pos = station.gridPos();
        dimension = monde.dimension().identifier();
        int maintenant = monde.getServer().getTickCount();
        Vec3 centre = Vec3.atCenterOf(c.boite.getCenter());
        vus.keySet().removeIf(p -> {
            if (p.hasDisconnected()) return true;
            if (p.level() == monde && proche(p, centre)) return false;
            retirer(p, maintenant);
            return true;
        });
        for (ServerPlayer p : monde.players()) {
            if (!proche(p, centre) || !ServerPlayNetworking.canSend(p, ProjectionPayload.TYPE)) continue;
            Montre avant = vus.get(p);
            if (avant != null && avant.plan == c.plan && avant.transform.equals(c.transform)) continue;
            if (avant == null || avant.plan != c.plan) {
                if (maintenant - DERNIER_PLAN.getOrDefault(p.getUUID(), -100) < 20 || !BlueprintContentsPayload.fits(c.plan)) continue;
                DERNIER_PLAN.put(p.getUUID(), maintenant);
                ServerPlayNetworking.send(p, new BlueprintContentsPayload(c.plan));
            }
            ServerPlayNetworking.send(p, new ProjectionPayload(ProjectionPayload.WORLD, pos, 0, dimension, false, c.plan.id(), ProjectionPayload.WORLD, c.transform.origin(), c.transform.rotation().index(), c.transform.anchor(), ProjectionLayers.ALL, SANS_PARTIES, maintenant));
            vus.put(p, new Montre(c.plan, c.transform));
        }
    }

    private static boolean proche(ServerPlayer p, Vec3 centre) {
        return p.position().distanceToSqr(centre) <= Regles.PORTEE_HOLOGRAMME * Regles.PORTEE_HOLOGRAMME;
    }

    private void retirer(ServerPlayer p, int t) {
        if (!p.hasDisconnected() && ServerPlayNetworking.canSend(p, ProjectionPayload.TYPE)) ServerPlayNetworking.send(p, ProjectionPayload.removal(ProjectionPayload.WORLD, pos, 0, dimension, t));
    }

    void fermer() {
        if (vus.isEmpty()) return;
        for (ServerPlayer p : vus.keySet()) retirer(p, p.level().getServer().getTickCount());
        vus.clear();
    }

    static void oublier() {
        DERNIER_PLAN.clear();
    }
}
