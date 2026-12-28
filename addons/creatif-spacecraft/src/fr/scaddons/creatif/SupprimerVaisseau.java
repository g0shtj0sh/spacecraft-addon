package fr.scaddons.creatif;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.attach.ServerShipAttachments;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.interact.ShipProtection;
import fr.scaddons.creatif.plans.PlansServeur;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * CTRL + clic droit avec le Blueprint créatif sur un vaisseau assemblé (ou Maj + clic droit, plan vierge) : le vaisseau disparaît.
 * Même voie que « /spacecraft ship delete » : ShipEntity.discard(), donc ni débris ni objets, et SpaceCraft nettoie lui-même
 * registre, GPS, sauvegardes et amarrages. Le client ne fait que demander : tout est revérifié ici.
 */
public final class SupprimerVaisseau {
    private SupprimerVaisseau() {}

    private static final Logger LOG = org.slf4j.LoggerFactory.getLogger("sc_creatif");

    /** Vaisseau visé à portée du Blueprint créatif, s'il n'est pas derrière un bloc du monde. Client et serveur. */
    public static ShipRaycast.Hit vise(Player p, Vec3 oeil) {
        Vec3 fin = oeil.add(p.getViewVector(1.0F).scale(PlanCreatif.RANGE));
        ShipRaycast.Hit hit = ShipManager.get(p.level()).raycast(oeil, fin).orElse(null);
        if (hit == null) return null;
        HitResult monde = p.pick(PlanCreatif.RANGE, 1.0F, false);
        return monde.getType() != HitResult.Type.MISS && monde.getLocation().distanceTo(oeil) <= hit.distance() ? null : hit;
    }

    /** En vol, Maj sert aussi à descendre : le premier appui prévient, le second sur le même vaisseau dans ce délai (ticks) supprime. */
    private static final int DELAI_CONFIRMATION = 60;
    private record Attente(UUID vaisseau, int tick) {}
    private static final Map<ServerPlayer, Attente> ATTENTES = new WeakHashMap<>();

    /** Demande du client. {@code maj} = geste Maj + clic droit (plan vierge seulement), sinon CTRL + clic droit. {@code shipId} = le vaisseau qu'il voit : si le serveur en voit un autre, rien ne se passe. */
    public static void demande(ServerPlayer p, int shipId, boolean maj) {
        Attente attente = ATTENTES.remove(p);
        if (!PlansServeur.estPlanCreatif(p.getMainHandItem())) return;
        // Maj avec un plan chargé = tourner / décharger : le client a vu un plan vierge, le serveur en a un chargé, on ne supprime pas.
        if (maj && PlanCreatif.isWrittenPlan(p.getMainHandItem())) return;
        if (!p.isCreative()) {
            refus(p, "creative", "Supprimer un vaisseau : réservé au mode créatif");
            return;
        }
        if (p.isPassenger()) {
            refus(p, "seated", "Quitte ton siège pour supprimer un vaisseau");
            return;
        }
        ShipRaycast.Hit hit = vise(p, p.getEyePosition());
        if (hit == null || hit.ship().getId() != shipId) {
            refus(p, "missed", "Vaisseau perdu de vue : vise-le encore");
            return;
        }
        ShipEntity ship = hit.ship();
        List<ShipEntity> parties = parties(ship);
        if (parties == null) {
            refus(p, "unloaded", "Une partie de ce vaisseau n'est pas chargée : rapproche-toi");
            return;
        }
        for (ShipEntity s : parties) if (!permis(p, s)) return;
        if (!ShipProtection.allowBreakSimulated(p, p.level(), ShipProtection.worldPos(ship, hit.localPos()),
                ship.getBlockState(hit.localPos()), null)) {
            refus(p, "protected", "Zone protégée : vaisseau gardé");
            return;
        }

        Component nom = ship.getCustomName();
        int blocs = 0;
        for (ShipEntity s : parties) blocs += s.getStorage().blockCount();
        if (maj && enVol(p)) {
            int now = p.level().getServer().getTickCount();
            if (attente == null || !attente.vaisseau().equals(ship.getUUID()) || now - attente.tick() > DELAI_CONFIRMATION) {
                ATTENTES.put(p, new Attente(ship.getUUID(), now));
                p.sendOverlayMessage((nom == null
                    ? Component.translatableWithFallback("message.sc_creatif.ship.confirm", "Refais Maj + clic droit pour supprimer ce vaisseau (%s blocs)", blocs)
                    : Component.translatableWithFallback("message.sc_creatif.ship.confirm_named", "Refais Maj + clic droit pour supprimer « %s » (%s blocs)", nom, blocs))
                    .withStyle(ChatFormatting.RED));
                return;
            }
        }
        LOG.info("{} supprime le vaisseau {} ({}, propriétaire {}) en {} : {} blocs, {} partie(s)", p.getScoreboardName(),
            ship.getUUID(), nom == null ? "sans nom" : nom.getString(), ShipOwnership.ownerLabel(ship).getString(),
            ship.blockPosition().toShortString(), blocs, parties.size());
        for (ShipEntity s : parties) s.discard();
        p.sendOverlayMessage((nom == null
            ? Component.translatableWithFallback("message.sc_creatif.ship.deleted", "Vaisseau supprimé (%s blocs)", blocs)
            : Component.translatableWithFallback("message.sc_creatif.ship.deleted_named", "« %s » supprimé (%s blocs)", nom, blocs))
            .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** Vol créatif ou jetpack : pas les pieds posés (SpaceCraft tient onGround à jour à bord aussi). */
    private static boolean enVol(ServerPlayer p) {
        return p.getAbilities().flying || !p.onGround();
    }

    /**
     * Le vaisseau et ce qui y tient par rotor, piston ou charnière : pour SpaceCraft ce sont des vaisseaux à part, mais seuls ils
     * resteraient à flotter. Un vaisseau seulement amarré (connecteur, train d'atterrissage) n'en fait pas partie.
     * null = une partie n'est pas chargée.
     */
    private static List<ShipEntity> parties(ShipEntity depart) {
        ServerLevel level = (ServerLevel) depart.level();
        Set<ShipEntity> vus = new LinkedHashSet<>();
        vus.add(depart);
        List<ShipEntity> file = new ArrayList<>(vus);
        for (int i = 0; i < file.size(); i++) {
            for (DockLink lien : file.get(i).dock().links()) {
                UUID autre = lien.kind() == DockLink.Kind.JOINT ? lien.other().shipOrNull() : null;
                if (autre == null) continue;
                if (!(level.getEntity(autre) instanceof ShipEntity s) || s.isRemoved()) return null;
                if (vus.add(s)) file.add(s);
            }
        }
        return file;
    }

    /** Mêmes droits que pour démonter le vaisseau, et personne d'autre à bord. */
    private static boolean permis(ServerPlayer p, ShipEntity s) {
        if (!p.mayBuild()) {
            p.sendOverlayMessage(Component.translatable("message.spacecraft.ship.no_permission").withStyle(ChatFormatting.RED));
            return false;
        }
        if (!ShipOwnership.checkModify(p, s)) return false;
        if (s.isUnreadable()) {
            p.sendOverlayMessage(Component.translatable("message.spacecraft.ship.unreadable", s.getId()).withStyle(ChatFormatting.RED));
            return false;
        }
        for (ServerPlayer autre : ServerShipAttachments.attachedTo(s)) if (autre != p) return occupe(p, autre);
        for (Entity e : s.getPassengers()) if (e instanceof ServerPlayer autre && autre != p) return occupe(p, autre);
        BlockPos[] interdit = new BlockPos[1];
        s.getStorage().forEachBlock((x, y, z, state) -> {
            if (interdit[0] != null) return;
            BlockPos monde = ShipProtection.worldPos(s, new BlockPos(x, y, z));
            if (!p.level().mayInteract(p, monde)) interdit[0] = monde;
        });
        if (interdit[0] == null) return true;
        p.sendOverlayMessage(Component.translatable("message.spacecraft.ship.protected", interdit[0].toShortString()).withStyle(ChatFormatting.RED));
        return false;
    }

    private static boolean occupe(ServerPlayer p, ServerPlayer autre) {
        p.sendOverlayMessage(Component.translatableWithFallback("message.sc_creatif.ship.occupied", "%s est à bord : vaisseau gardé",
            autre.getDisplayName()).withStyle(ChatFormatting.RED));
        return false;
    }

    private static void refus(ServerPlayer p, String cle, String texte) {
        p.sendOverlayMessage(Component.translatableWithFallback("message.sc_creatif.ship." + cle, texte).withStyle(ChatFormatting.RED));
    }
}
