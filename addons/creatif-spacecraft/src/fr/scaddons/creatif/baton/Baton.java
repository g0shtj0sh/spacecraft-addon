package fr.scaddons.creatif.baton;

import com.mojang.serialization.Codec;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.attach.ServerShipAttachments;
import com.spacecraft.ship.collision.ShipImpact;
import com.spacecraft.ship.dock.DockingService;
import com.spacecraft.ship.dock.ShipCluster;
import com.spacecraft.ship.dock.ShipDockState;
import com.spacecraft.ship.interact.ShipProtection;
import com.spacecraft.ship.physics.GravityField;
import com.spacecraft.ship.physics.RigidBodyState;
import com.spacecraft.ship.physics.ShipForces;
import fr.scaddons.creatif.Creatif;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import fr.scaddons.creatif.SupprimerVaisseau;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.slf4j.Logger;

/**
 * Bâton à vaisseaux, côté serveur : qui porte quoi, droits, et fin de transport.
 * Le vaisseau n'est jamais téléporté : {@link ForceBaton} le tire, SpaceCraft garde collisions, passagers, amarrages et pièces mobiles.
 * Toute fin imprévue (déconnexion, mort, autre objet en main, trop loin…) le fige en l'air au lieu de le laisser tomber.
 */
public final class Baton {
    private Baton() {}

    private static final Logger LOG = org.slf4j.LoggerFactory.getLogger("sc_creatif");

    static final double DISTANCE_MIN = 3.0, DISTANCE_MAX = 64.0, PERDU = 112.0;
    private static final double PAS_ANGLE = Math.toRadians(15.0);
    /** Descente : hauteur maximale, au-delà le vaisseau est figé. */
    private static final double CHUTE_MAX = 256.0;
    private static final int CRANS_MAX = 8, ATTENTE_GROUPE = 20, GELE_MAX = 60;

    private static final Map<ServerPlayer, Transport> PORTES = new IdentityHashMap<>();
    /** Vaisseau qui reçoit la force : lu à chaque sous-pas de la physique. */
    private static final Map<ShipEntity, Transport> CORPS = new IdentityHashMap<>();
    private static boolean forceInscrite;

    /** Sauvegardée avec le vaisseau pendant le transport : après un plantage, il revient figé et ne tombe pas. */
    private static final AttachmentType<Boolean> EN_TRANSPORT = AttachmentRegistry.create(
        Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "en_transport"), b -> b.persistent(Codec.BOOL));

    static Transport parCorps(ShipEntity ship) {
        return CORPS.isEmpty() ? null : CORPS.get(ship);
    }

    public static boolean estBaton(ItemStack s) {
        return Creatif.estBaton(s);
    }

    public static void register() {
        BatonPayloads.register();
        // Le bâton ne casse ni ne frappe rien : son clic gauche sert à figer et à libérer.
        AttackBlockCallback.EVENT.register((p, l, main, pos, face) -> estBaton(p.getItemInHand(main)) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackEntityCallback.EVENT.register((p, l, main, e, hit) -> estBaton(p.getItemInHand(main)) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerPlayNetworking.registerGlobalReceiver(BatonPayloads.Geste.TYPE, (g, ctx) -> geste(ctx.player(), g));
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            if (forceInscrite) return;
            forceInscrite = true;
            ShipForces.register(new ForceBaton());
        });
        ServerTickEvents.START_LEVEL_TICK.register(Baton::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            Transport t = PORTES.get(h.player);
            if (t != null && t.mode != Transport.Mode.DESCENTE) figer(t, null);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            for (Transport t : List.copyOf(PORTES.values())) figer(t, null);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            PORTES.clear();
            CORPS.clear();
        });
        ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof ShipEntity ship && ((AttachmentTarget) ship).removeAttached(EN_TRANSPORT) != null) {
                ship.setAnchored(true);
                LOG.info("Vaisseau {} rechargé en plein transport : figé en {}", ship.getUUID(), ship.blockPosition().toShortString());
            }
        });
        EntityTrackingEvents.START_TRACKING.register((e, joueur) -> {
            if (PORTES.isEmpty() || !(e instanceof ShipEntity ship)) return;
            for (Transport t : PORTES.values()) if (t.vaisseau == ship && t.mode == Transport.Mode.PORTE) envoyer(joueur, etat(t, phase(t)));
        });
    }

    // --- Gestes ----------------------------------------------------------------------------------

    private static void geste(ServerPlayer p, BatonPayloads.Geste g) {
        if (!estBaton(p.getMainHandItem())) return;
        Transport t = PORTES.get(p);
        switch (g.action()) {
            case BatonPayloads.PRENDRE -> {
                // Repris pendant sa descente ou sa course : le transport en cours se termine, un neuf commence.
                if (t != null && t.mode != Transport.Mode.PORTE && t.vaisseau.getId() == g.vaisseau()) {
                    finir(t, BatonPayloads.FINI);
                    t = null;
                }
                if (t == null) prendre(p, g.vaisseau());
                else if (t.vaisseau.getId() != g.vaisseau()) refus(p, "busy");
            }
            case BatonPayloads.LIBERER -> {
                if (t == null) liberer(p, g.vaisseau());
            }
            default -> {
                if (t == null || t.mode != Transport.Mode.PORTE) return;
                int n = Math.clamp(g.valeur(), -CRANS_MAX, CRANS_MAX);
                switch (g.action()) {
                    case BatonPayloads.POSER -> descendre(t);
                    case BatonPayloads.FIGER -> figer(t, "frozen");
                    case BatonPayloads.DISTANCE -> {
                        // Pas d'un dixième de la distance : fin de près, rapide de loin.
                        t.distance = Math.clamp(t.distance * Math.pow(1.1, n), DISTANCE_MIN, DISTANCE_MAX);
                        annoncer(t, phase(t));
                    }
                    case BatonPayloads.CHARGER -> {
                        t.charge = n > 0;
                        annoncer(t, phase(t));
                    }
                    case BatonPayloads.LANCER -> lancer(t);
                    case BatonPayloads.LACET -> tourner(t, new Vector3d(0, 1, 0), n);
                    case BatonPayloads.TANGAGE -> tourner(t, droite(p), n);
                    case BatonPayloads.ROULIS -> tourner(t, droite(p).rotateY(Math.PI / 2), n);
                    case BatonPayloads.A_PLAT -> t.voulue.set(Calcul.aPlat(t.voulue));
                    default -> { }
                }
            }
        }
    }

    /** Droite du joueur, ramenée au plus proche des quatre points cardinaux : les pas de 15° retombent toujours juste. */
    private static Vector3d droite(ServerPlayer p) {
        double cap = Math.round(p.getYRot() / 90.0) * (Math.PI / 2);
        return new Vector3d(-Math.cos(cap), 0, -Math.sin(cap));
    }

    private static void tourner(Transport t, Vector3d axe, int pas) {
        t.voulue.premul(new Quaterniond().rotationAxis(pas * PAS_ANGLE, axe.x, axe.y, axe.z)).normalize();
    }

    /** Vaisseau que le joueur peut manipuler : créatif, visé, à lui (et tout ce qui y est amarré), personne d'autre aux commandes. null = refusé, déjà dit. */
    private static ShipEntity permis(ServerPlayer p, int shipId, boolean refuserPilote) {
        if (!p.isCreative() || !p.mayBuild()) return refus(p, "creative");
        if (p.isPassenger()) return refus(p, "seated");
        ShipRaycast.Hit hit = SupprimerVaisseau.vise(p, p.getEyePosition());
        if (hit == null || hit.ship().getId() != shipId) return refus(p, "missed");
        ShipEntity ship = hit.ship();
        ShipCluster c = ship.dock().cluster();
        if (c == null ? ship.dock().physicsMode(ship) == ShipDockState.PhysicsMode.FROZEN : c.isHeld()) return refus(p, "unloaded");
        if (c != null && (c.isWorldLinked() || c.worldJoint() != null)) return refus(p, "docked_world");
        for (ShipEntity m : Transport.membres(ship)) {
            if (!ShipOwnership.checkModify(p, m)) return null;
            if (m.isUnreadable()) return refus(p, "unreadable");
            if (refuserPilote && m.commander() != null) return refus(p, "piloted");
            for (Transport t : PORTES.values()) if (Transport.membres(t.vaisseau).contains(m)) return refus(p, "already");
        }
        if (ServerShipAttachments.shipOf(p) instanceof ShipEntity bord && Transport.membres(ship).contains(bord)) return refus(p, "aboard");
        if (!ShipProtection.allowBreakSimulated(p, p.level(), ShipProtection.worldPos(ship, hit.localPos()), ship.getBlockState(hit.localPos()), null)
            || !p.level().mayInteract(p, ShipProtection.worldPos(ship, hit.localPos()))) return refus(p, "protected");
        return ship;
    }

    private static void prendre(ServerPlayer p, int shipId) {
        ShipEntity ship = permis(p, shipId, true);
        if (ship == null) return;
        ShipRaycast.Hit hit = SupprimerVaisseau.vise(p, p.getEyePosition());
        Transport t = new Transport(p, ship);
        t.distance = Math.clamp(hit.distance(), DISTANCE_MIN, DISTANCE_MAX);
        Vec3 point = p.getEyePosition().add(p.getViewVector(1.0F).scale(hit.distance()));
        t.ecart.set(ship.getTransform().position()).sub(point.x, point.y, point.z);
        t.prise.set((float) hit.localLocation().x, (float) hit.localLocation().y, (float) hit.localLocation().z);
        t.voulue.set(ship.getTransform().rotation());
        for (ShipEntity m : Transport.membres(ship)) if (m.isAnchored()) m.setAnchored(false);
        amarrages(ship).markDirty();
        ((AttachmentTarget) ship).setAttached(EN_TRANSPORT, true);
        PORTES.put(p, t);
        ship.wakeUp();
        annoncer(t, BatonPayloads.PORTE);
        message(p, "taken", ChatFormatting.AQUA);
        son(p, "prise");
        for (ShipEntity m : Transport.membres(ship))
            for (ServerPlayer autre : ServerShipAttachments.attachedTo(m))
                autre.sendOverlayMessage(Component.translatable("message.sc_creatif.baton.moved_by", p.getDisplayName()).withStyle(ChatFormatting.AQUA));
        LOG.info("{} prend le vaisseau {} (propriétaire {}) en {}", p.getScoreboardName(), ship.getUUID(),
            ShipOwnership.ownerLabel(ship).getString(), ship.blockPosition().toShortString());
    }

    /** Vaisseau figé, sans le prendre : il reprend sa physique sur place (décollage en l'air, pilote déjà à bord). */
    private static void liberer(ServerPlayer p, int shipId) {
        ShipEntity ship = permis(p, shipId, false);
        if (ship == null) return;
        boolean fige = false;
        for (ShipEntity m : Transport.membres(ship)) {
            if (!m.isAnchored()) continue;
            m.setAnchored(false);
            fige = true;
        }
        if (!fige) return;
        amarrages(ship).markDirty();
        message(p, "unfrozen", ChatFormatting.AQUA);
    }

    private static void descendre(Transport t) {
        son(t.joueur, "poser");
        if (GravityField.magnitude(t.vaisseau.level(), t.vaisseau.getY()) <= 0.0) {
            // Espace : rien ne le ferait tomber, il reste où il est, libre.
            finir(t, BatonPayloads.FINI);
            for (ShipEntity m : Transport.membres(t.vaisseau)) m.stopMotion();
            message(t.joueur, "released", ChatFormatting.AQUA);
            return;
        }
        t.mode = Transport.Mode.DESCENTE;
        t.ticks = 0;
        t.depart.set(t.vaisseau.getTransform().position());
        annoncer(t, BatonPayloads.FINI);
        message(t.joueur, "landing", ChatFormatting.AQUA);
    }

    /**
     * Poussée en ligne droite dans le sens du regard, jusqu'à un point d'arrêt libre, puis figé. Jamais avec quelqu'un à bord ni un vaisseau
     * amarré. Refusé, il reste porté.
     */
    private static void lancer(Transport t) {
        t.charge = false;
        annoncer(t, phase(t));
        ShipEntity ship = t.vaisseau;
        List<ShipEntity> membres = Transport.membres(ship);
        ShipCluster c = ship.dock().cluster();
        // Les pièces mobiles sont des membres reliés par une articulation : elles partent avec lui.
        if (c != null && (!c.isDynamic() || membres.size() > 1 + c.joints().size())) {
            refus(t.joueur, "throw_docked");
            return;
        }
        if (occupe(membres)) {
            refus(t.joueur, "throw_aboard");
            return;
        }
        Vec3 sens = t.joueur.getViewVector(1.0F);
        Sonde sonde = new Sonde(ship, membres, sens);
        double course = Math.min(Calcul.COURSE, sonde.libre(ship, membres, Calcul.COURSE + Calcul.MARGE) - Calcul.MARGE);
        if (course < 1.0) {
            refus(t.joueur, "throw_blocked");
            return;
        }
        t.sonde = sonde;
        t.course = course;
        t.sens.set(sens.x, sens.y, sens.z);
        t.depart.set(ship.getTransform().position());
        t.voulue.set(ship.getTransform().rotation());
        t.ticks = t.bloque = 0;
        t.mode = Transport.Mode.LANCE;
        annoncer(t, BatonPayloads.LANCE);
        message(t.joueur, "thrown", ChatFormatting.AQUA);
        son(t.joueur, "lancer");
        LOG.info("{} lance le vaisseau {} depuis {}, course {} blocs", t.joueur.getScoreboardName(), ship.getUUID(), ship.blockPosition().toShortString(),
            Math.round(course));
    }

    private static boolean occupe(List<ShipEntity> membres) {
        for (ShipEntity m : membres) if (m.commander() != null || ServerShipAttachments.hasAttached(m)) return true;
        return false;
    }

    /** Pièce la plus lourde de l'ensemble : ancrer une petite pièce mobile laisserait la coque pendre à son articulation. */
    private static ShipEntity principal(ShipEntity ship) {
        ShipEntity lourd = ship;
        for (ShipEntity m : Transport.membres(ship)) if (m.getMass() > lourd.getMass()) lourd = m;
        return lourd;
    }

    private static void figer(Transport t, String cle) {
        finir(t, BatonPayloads.FIGE);
        if (t.vaisseau.isRemoved()) return;
        for (ShipEntity m : Transport.membres(t.vaisseau)) m.stopMotion();
        principal(t.vaisseau).setAnchored(true);
        amarrages(t.vaisseau).markDirty();
        if (cle != null) {
            message(t.joueur, cle, ChatFormatting.AQUA);
            son(t.joueur, "figer");
        }
        LOG.info("Vaisseau {} figé en {} par le bâton de {}", t.vaisseau.getUUID(), t.vaisseau.blockPosition().toShortString(),
            t.joueur.getScoreboardName());
    }

    private static void finir(Transport t, int phase) {
        PORTES.remove(t.joueur, t);
        if (t.corps != null) CORPS.remove(t.corps, t);
        if (!t.vaisseau.isRemoved()) ((AttachmentTarget) t.vaisseau).removeAttached(EN_TRANSPORT);
        annoncer(t, phase);
    }

    // --- Chaque tick -----------------------------------------------------------------------------

    private static void tick(ServerLevel level) {
        if (PORTES.isEmpty()) return;
        for (Transport t : List.copyOf(PORTES.values())) if (t.vaisseau.level() == level) avancer(t);
    }

    private static void avancer(Transport t) {
        ShipEntity ship = t.vaisseau;
        if (ship.isRemoved()) {
            finir(t, BatonPayloads.FINI);
            return;
        }
        boolean porte = t.mode == Transport.Mode.PORTE;
        if (porte && !tient(t)) {
            figer(t, "lost");
            return;
        }
        ShipCluster c = ship.dock().cluster();
        if (c != null && !c.isDynamic()) {
            // Juste après la prise d'un groupe figé, SpaceCraft le recompose à la fin du tick.
            if (++t.attente > ATTENTE_GROUPE) figer(t, "docked_world");
            return;
        }
        t.attente = 0;
        t.gele = ship.isFrozen() ? t.gele + 1 : 0;
        if (t.gele > GELE_MAX) {
            figer(t, "unloaded");
            return;
        }
        corps(t, c);

        Vector3d position = new Vector3d(ship.getTransform().position());
        Calcul.rotation(ship.getTransform().rotation(), t.voulue, t.rayon, t.rotation);
        if (porte) {
            Vec3 oeil = t.joueur.getEyePosition(), regard = t.joueur.getViewVector(1.0F);
            Vector3d cible = new Vector3d(regard.x, regard.y, regard.z).mul(t.distance).add(oeil.x, oeil.y, oeil.z).add(t.ecart);
            Calcul.translation(position, cible, t.rayon, t.rotation, t.vitesse);
        } else if (t.mode == Transport.Mode.LANCE) {
            if (!courir(t, position)) return;
        } else {
            t.ticks++;
            ShipEntity repere = c == null ? ship : c.frame();
            t.bloque = t.ticks > 10 && Math.abs(ship.getVelocity().y()) < 0.3 ? t.bloque + 1 : 0;
            if (t.ticks > 1 && repere.isSupported() || t.bloque > 10) {
                finir(t, BatonPayloads.FINI);
                return;
            }
            if (t.depart.y - position.y > CHUTE_MAX || position.y < ship.level().getMinY()) {
                figer(t, "no_ground");
                return;
            }
            Calcul.translation(position, new Vector3d(t.depart.x, position.y, t.depart.z), t.rayon, t.rotation, t.vitesse);
            t.vitesse.y = -Calcul.V_DESCENTE;
        }
        if (c != null) {
            // La force s'applique au centre du groupe : même mouvement, vu de ce centre.
            RigidBodyState etat = c.groupState(c.composite(), new RigidBodyState());
            t.vitesse.sub(new Vector3d(t.rotation).cross(position.sub(etat.position)));
        }
    }

    /** Course d'un vaisseau lancé. Faux : elle est finie, il est figé. */
    private static boolean courir(Transport t, Vector3d position) {
        ShipEntity ship = t.vaisseau;
        List<ShipEntity> membres = Transport.membres(ship);
        double fait = new Vector3d(position).sub(t.depart).dot(t.sens);
        if (occupe(membres)) {
            figer(t, "throw_boarded");
            return false;
        }
        // Un relevé tous les 4 ticks, décalé selon le joueur : un bloc posé ou un autre vaisseau raccourcit la course.
        if ((++t.ticks + t.joueur.getId()) % 4 == 0 && t.course - fait > 0.5)
            t.course = Math.min(t.course, fait + sonde(t, membres, t.course - fait + Calcul.MARGE) - Calcul.MARGE);
        double reste = t.course - fait;
        t.bloque = t.ticks > 8 && reste > 1.0 && ship.getVelocity().length() < 1.0 ? t.bloque + 1 : 0;
        if (reste < 0.15 || t.ticks >= Calcul.TICKS_LANCER || t.bloque > 4) {
            figer(t, "frozen");
            return false;
        }
        Calcul.translation(position, new Vector3d(t.sens).mul(t.course).add(t.depart), t.rayon, t.rotation, t.vitesse);
        return true;
    }

    /** Durée du plus long relevé depuis le démarrage, en µs : lue par les essais. */
    static long pireReleve;

    private static double sonde(Transport t, List<ShipEntity> membres, double max) {
        long debut = System.nanoTime();
        double libre = t.sonde.libre(t.vaisseau, membres, max);
        pireReleve = Math.max(pireReleve, (System.nanoTime() - debut) / 1000);
        return libre;
    }

    /** Conditions d'un transport : tout écart le termine, vaisseau figé. */
    private static boolean tient(Transport t) {
        ServerPlayer p = t.joueur;
        if (p.isRemoved() || !p.isAlive() || p.hasDisconnected() || p.level() != t.vaisseau.level()) return false;
        if (!p.isCreative() || p.isPassenger() || !estBaton(p.getMainHandItem())) return false;
        double loin = PERDU + t.rayon;
        if (p.getEyePosition().distanceToSqr(t.vaisseau.position()) > loin * loin) return false;
        ShipEntity bord = ServerShipAttachments.shipOf(p);
        for (ShipEntity m : Transport.membres(t.vaisseau)) if (m == bord || m.commander() != null || !ShipOwnership.mayModify(p, m)) return false;
        return true;
    }

    /** Masse, inertie et rayon du vaisseau ou de son groupe ; le rayon n'est refait que si le groupe change. */
    private static void corps(Transport t, ShipCluster c) {
        ShipEntity corps = c == null ? t.vaisseau : c.members().getLast();
        if (t.corps != corps || t.groupe != c || t.rayon == 0.0) {
            if (t.corps != null) CORPS.remove(t.corps, t);
            t.corps = corps;
            t.groupe = c;
            CORPS.put(corps, t);
            double rayon = 1.0;
            for (ShipEntity m : Transport.membres(t.vaisseau))
                rayon = Math.max(rayon, m.position().distanceTo(t.vaisseau.position()) + m.getBoundingRadius());
            t.rayon = rayon;
            t.alphaMax = Calcul.alphaMax(rayon);
        }
        t.masse = corps.physicsMass();
        corps.physicsInertia(t.inertie);
    }

    // --- Chocs -----------------------------------------------------------------------------------

    /** Chocs à transformer en dégâts, moins ceux d'un vaisseau porté : ni lui, ni ce qu'il touche ne s'abîme. */
    public static List<ShipImpact> sansDegats(ShipEntity ship, List<ShipImpact> chocs) {
        if (PORTES.isEmpty() || chocs.isEmpty()) return chocs;
        Set<UUID> portes = new LinkedHashSet<>();
        for (Transport t : PORTES.values()) for (ShipEntity m : Transport.membres(t.vaisseau)) portes.add(m.getUUID());
        if (portes.contains(ship.getUUID())) return List.of();
        List<ShipImpact> reste = new ArrayList<>(chocs);
        reste.removeIf(c -> c.otherShip() != null && portes.contains(c.otherShip()));
        return reste;
    }

    // --- Messages et réseau ----------------------------------------------------------------------

    private static DockingService amarrages(ShipEntity ship) {
        return DockingService.get((ServerLevel) ship.level());
    }

    private static BatonPayloads.Etat etat(Transport t, int phase) {
        return new BatonPayloads.Etat(t.joueur.getId(), t.vaisseau.getId(), phase, (float) t.distance, new org.joml.Vector3f(t.prise));
    }

    private static int phase(Transport t) {
        return t.charge ? BatonPayloads.CHARGE : BatonPayloads.PORTE;
    }

    private static void annoncer(Transport t, int phase) {
        BatonPayloads.Etat etat = etat(t, phase);
        Set<ServerPlayer> joueurs = new LinkedHashSet<>(PlayerLookup.tracking(t.vaisseau));
        joueurs.add(t.joueur);
        for (ServerPlayer p : joueurs) envoyer(p, etat);
    }

    private static void envoyer(ServerPlayer p, BatonPayloads.Etat etat) {
        if (!p.hasDisconnected() && ServerPlayNetworking.canSend(p, BatonPayloads.Etat.TYPE)) ServerPlayNetworking.send(p, etat);
    }

    /** Nos sons, sans rien inscrire au registre : entendus autour du joueur. La tenue, elle, se joue chez chaque client avec le rayon. */
    private static void son(ServerPlayer p, String nom) {
        if (p.hasDisconnected()) return;
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), Holder.direct(SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "baton." + nom))), SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    private static void message(ServerPlayer p, String cle, ChatFormatting couleur) {
        if (!p.hasDisconnected()) p.sendOverlayMessage(Component.translatable("message.sc_creatif.baton." + cle).withStyle(couleur));
    }

    private static ShipEntity refus(ServerPlayer p, String cle) {
        message(p, cle, ChatFormatting.RED);
        return null;
    }
}
