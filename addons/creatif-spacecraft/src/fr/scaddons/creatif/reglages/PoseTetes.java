package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.blueprint.BlueprintPrinter.Reason;
import com.spacecraft.blueprint.BlueprintPrinter.Result;
import com.spacecraft.blueprint.BlueprintSettings;
import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.assembly.LocalMapping;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.dock.LocalTransform;
import com.spacecraft.ship.joint.JointAxis;
import com.spacecraft.ship.joint.JointSettings;
import com.spacecraft.ship.math.AxisRotation;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.ship.storage.ShipBlockStorage;
import com.spacecraft.space.earth.EarthLayout;
import com.spacecraft.space.earth.EarthLayouts;
import com.spacecraft.space.earth.EarthMapping;
import com.spacecraft.space.orbit.LevelOccupancyProbe;
import com.spacecraft.space.slice.SpaceSliceLevels;
import com.spacecraft.space.slice.SpaceSlices;
import fr.scaddons.creatif.Creatif;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.ship.interact.ShipProtection;
import fr.scaddons.creatif.mixin.JointHeadsAccess;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * Pose des parties mobiles d'un plan pendant l'impression par SpaceCraft : tout est contrôlé et préparé AVANT que la coque existe
 * (un refus n'a rien à défaire), puis chaque partie est ajoutée au monde et liée à sa base à la place de la tête nue offerte.
 * Une partie garde ses axes : seul son lien tourne avec la coque, donc aucun de ses blocs n'est réorienté.
 */
public final class PoseTetes {
    private static final ThreadLocal<PoseTetes> EN_COURS = new ThreadLocal<>();
    /** Écart max (blocs) entre un demandeur ordinaire et tout point du vaisseau : règle de l'imprimante. */
    private static final double PORTEE = BlueprintPrinter.MAX_EXTENT;

    /** base : position dans le vaisseau du porteur. */
    private record Prete(Tetes.Tete tete, ShipEntity ship, BlockPos base, BlockPos haut, LocalTransform zero, JointAxis axe) {}

    /** Pose d'un plan de SpaceCraft 0.4.0 par le Blueprint créatif : le plan entier, et ses parties que nous montons. */
    private record Natif(BlueprintData entier, BlueprintData coque, Tetes tetes) {}

    private static final ThreadLocal<Natif> NATIF = new ThreadLocal<>();

    private final BlueprintPrinter.Request demande;
    private final List<Prete> pretes = new ArrayList<>();
    private int posees;

    private PoseTetes(BlueprintPrinter.Request demande) {
        this.demande = demande;
    }

    public static void finir() {
        EN_COURS.remove();
    }

    static int posees() {
        PoseTetes c = EN_COURS.get();
        return c == null ? 0 : c.posees;
    }

    /** Ce que le Blueprint créatif donne à l'imprimante, coin de la boîte compris : la coque seule, ses parties venant à leur angle. */
    public static BlueprintData coque(BlueprintData plan) {
        return Plans.vue(plan, 0);
    }

    public static int parties(BlueprintData plan) {
        Tetes t = Tetes.de(plan);
        return plan.parts().size() + (t == null ? 0 : t.liste().size());
    }

    /**
     * Pose par le Blueprint créatif : les parties mobiles reviennent à l'angle enregistré, comme depuis la 0.9.0 (SpaceCraft seul les
     * imprime au repos, et refuse le plan si elles s'y touchent). Il ne voit donc que la coque : aucune partie n'est posée deux fois.
     */
    public static Result imprimer(ServerLevel level, BlueprintData plan, BlueprintPrinter.Placement placement, BlueprintPrinter.Request demande) {
        if (plan.parts().isEmpty()) return BlueprintPrinter.print(level, plan, placement, demande);
        BlueprintData coque = coque(plan);
        NATIF.set(new Natif(plan, coque, Tetes.natives(plan)));
        try {
            return BlueprintPrinter.print(level, coque, placement, demande);
        } finally {
            NATIF.remove();
        }
    }

    /** Le plan enregistré dont « imprime » est la coque, ou lui-même : le sceau couvre le plan entier. */
    public static BlueprintData entier(BlueprintData imprime) {
        Natif n = NATIF.get();
        return n != null && n.coque() == imprime ? n.entier() : imprime;
    }

    // ---- avant la coque ----

    /** Appelé quand la coque est acceptée et pas encore créée. Renvoie un refus pour le plan entier, ou null. */
    public static Result.@Nullable Refused preparer(ServerLevel level, BlueprintData plan, BlueprintPrinter.Placement placement, BlueprintPrinter.Request demande) {
        EN_COURS.remove();
        Natif n = NATIF.get();
        Tetes tetes = n != null && n.coque() == plan ? n.tetes() : Tetes.de(plan);
        if (tetes == null) return null;
        if (tetes.refus() != null) {
            return switch (tetes.refus()) {
                case "version" -> refus(Reason.UNUSABLE, "heads_version", "ses parties mobiles viennent d'une version plus récente de Creatif SpaceCraft");
                case "taille" -> refus(Reason.TOO_LARGE, "heads_size", "trop de blocs ou de parties mobiles pour ce serveur");
                default -> refus(Reason.BROKEN, "heads_broken", "ses parties mobiles sont abîmées ou trafiquées");
            };
        }
        PoseTetes c = new PoseTetes(demande);
        Result.Refused refus;
        try {
            refus = c.construire(level, plan, tetes, placement);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Creatif.log("plan « " + plan.name() + " » : parties mobiles non préparées (" + e + ")");
            refus = refus(Reason.FAILED, "heads_failed", "parties mobiles impossibles à préparer (voir le journal)");
        }
        if (refus == null) EN_COURS.set(c);
        return refus;
    }

    private Result.@Nullable Refused construire(ServerLevel level, BlueprintData plan, Tetes tetes, BlueprintPrinter.Placement placement)
        throws ReflectiveOperationException {
        int blocs = plan.blockCount() + tetes.blocs();
        if (blocs > BlueprintSettings.MAX_BLOCKS.get() || plan.sectionCount() + tetes.sections() > BlueprintSettings.MAX_SECTIONS.get() || !ShipSettings.fitsShipLimit(blocs) || tetes.liste().size() > JointSettings.maxJointsPerCluster) {
            return refus(Reason.TOO_LARGE, "heads_size", "trop de blocs ou de parties mobiles pour ce serveur");
        }
        List<LocalMapping> versVaisseau = new ArrayList<>(List.of(Plans.versVaisseau(plan, placement.rotation()))); // plan -> vaisseau, par grille
        BlockPos min = placement.min();
        List<LocalTransform> monde = new ArrayList<>(List.of(new LocalTransform(new Quaterniond(), new Vector3d(min.getX(), min.getY(), min.getZ()))));
        List<BlockPos> cases = new ArrayList<>();
        for (Tetes.Tete t : tetes.liste()) {
            LocalMapping parent = versVaisseau.get(t.parent()), moi = Plans.versVaisseau(t.plan(), AxisRotation.IDENTITY);
            BlueprintData porteur = t.parent() == 0 ? plan : tetes.liste().get(t.parent() - 1).plan();
            Object pose = Disposition.construire(t.plan());
            if (pose instanceof Result.Refused r) return r;
            LocalTransform parentC = DockLink.continuous(parent);
            LocalTransform zero = parentC.compose(t.zero()).compose(DockLink.continuous(moi).inverse());
            JointAxis axe = t.axe(porteur.getBlockState(t.base())).mapped(parentC);
            LocalTransform ici = monde.get(t.parent()).compose(axe.motion(t.valeur())).compose(zero);
            ShipEntity ship = ShipEntity.create(level, (ShipBlockStorage) pose, BlockPos.containing(ici.translation().x(), ici.translation().y(), ici.translation().z()));
            ship.setPose(ici.apply(ship.getCenterOfMass(), new Vector3d()), new Quaterniond(ici.rotation()));
            versVaisseau.add(moi);
            monde.add(ici);
            pretes.add(new Prete(t, ship, parent.apply(t.base()), moi.apply(t.tete()), zero, axe));
            Result.Refused r = place(level, ship, cases);
            if (r != null) return r;
        }
        ServerPlayer acteur = demande.actor();
        if (acteur != null) { // zones protégées : chaque bloc des parties, comme une vraie pose
            BlockPos interdite = ShipProtection.firstDeniedPlacement(acteur, level, cases);
            if (interdite != null) return refus(Reason.PROTECTED_AREA, "heads_protected", "une partie mobile tomberait dans une zone protégée");
        }
        return null;
    }

    /** Règles du monde de l'imprimante, pour une partie dans sa pose (elle peut être de biais). */
    private Result.@Nullable Refused place(ServerLevel level, ShipEntity ship, List<BlockPos> cases) throws ReflectiveOperationException {
        ShipTransform pose = ship.getTransform();
        BoundingBox b = ship.getStorage().bounds();
        AABB boite = pose.toWorldAabb(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
        ServerPlayer acteur = demande.actor();
        if (!demande.trusted() && (acteur == null || loin(acteur, boite) > PORTEE)) {
            return refus(Reason.TOO_FAR, "heads_far", "une partie mobile serait trop loin de toi");
        }
        BlockPos bas = BlockPos.containing(boite.getMinPosition()), haut = BlockPos.containing(boite.getMaxPosition());
        if (level.isOutsideBuildHeight(bas.getY()) || level.isOutsideBuildHeight(haut.getY())
            || !level.getWorldBorder().isWithinBounds(bas) || !level.getWorldBorder().isWithinBounds(haut)) {
            return refus(Reason.OUTSIDE_WORLD, "heads_outside", "une partie mobile sortirait du monde");
        }
        OptionalInt tranche = SpaceSliceLevels.indexOf(level);
        if (tranche.isPresent()) {
            double y = SpaceSlices.toGlobalY(tranche.getAsInt(), 0.0);
            if (EarthMapping.distance(EarthLayouts.current(level.getServer()), boite.getMinPosition().add(0.0, y, 0.0), boite.getMaxPosition().add(0.0, y, 0.0))
                < EarthLayout.CLEARANCE_MARGIN - EarthMapping.CLEARANCE_TOLERANCE) {
                return refus(Reason.NEAR_EARTH, "heads_earth", "une partie mobile serait trop près de la Terre");
            }
        }
        if (!LevelOccupancyProbe.chunksReady(level, boite)) return refus(Reason.NOT_LOADED, "heads_unloaded", "une partie mobile tomberait dans une zone pas chargée");
        BlockPos gene = Bras.obstacle(level, ship, pose);
        if (gene != null) {
            return refus(Reason.BLOCKED_BLOCK, "heads_blocked", "pas la place pour une partie mobile (bloc ou vaisseau en %s)", gene.toShortString());
        }
        for (Entity e : level.getEntities((Entity) null, boite, LevelOccupancyProbe::blocksArrival)) {
            if (touche(ship, pose, e.getBoundingBox())) {
                return e == acteur ? refus(Reason.BLOCKED_ENTITY, "heads_you", "tu es à la place d'une partie mobile")
                    : refus(Reason.BLOCKED_ENTITY, "heads_entity", "une créature ou un joueur est à la place d'une partie mobile");
            }
        }
        ship.getStorage().forEachBlock((x, y, z, s) -> {
            Vector3d m = pose.localToWorld(x + 0.5, y + 0.5, z + 0.5, new Vector3d());
            cases.add(BlockPos.containing(m.x, m.y, m.z));
        });
        return null;
    }

    private static double loin(ServerPlayer p, AABB b) {
        double x = Math.max(Math.abs(p.getX() - b.minX), Math.abs(p.getX() - b.maxX)), y = Math.max(Math.abs(p.getY() - b.minY), Math.abs(p.getY() - b.maxY)),
            z = Math.max(Math.abs(p.getZ() - b.minZ), Math.abs(p.getZ() - b.maxZ));
        return Math.sqrt(x * x + y * y + z * z);
    }

    /** Un bloc de la partie sous un point de la boîte (points tous les demi-blocs au plus) ? */
    private static boolean touche(ShipEntity ship, ShipTransform pose, AABB b) {
        Vector3d l = new Vector3d();
        int nx = pas(b.getXsize()), ny = pas(b.getYsize()), nz = pas(b.getZsize());
        for (int i = 0; i <= nx; i++) for (int j = 0; j <= ny; j++) for (int k = 0; k <= nz; k++) {
            pose.worldToLocal(new Vector3d(b.minX + b.getXsize() * i / nx, b.minY + b.getYsize() * j / ny, b.minZ + b.getZsize() * k / nz), l);
            if (!ship.getBlockState(BlockPos.containing(l.x, l.y, l.z)).isAir()) return true;
        }
        return false;
    }

    private static int pas(double taille) {
        return Math.clamp((int) Math.ceil(taille * 2.0), 1, 16);
    }

    private static Result.Refused refus(Reason r, String cle, String texte, Object... args) {
        return new Result.Refused(r, Component.translatableWithFallback("message.sc_creatif.plan." + cle, texte, args));
    }

    // ---- après la coque ----

    /** À la place de la tête offerte par SpaceCraft : vrai si cette base de la coque a reçu sa partie. */
    public static boolean monter(JointBaseBlockEntity base, @Nullable ShipEntity coque) {
        PoseTetes c = EN_COURS.get();
        return c != null && coque != null && c.monter(0, base, coque);
    }

    private boolean monter(int parent, JointBaseBlockEntity base, ShipEntity porteur) {
        for (int i = 0; i < pretes.size(); i++) {
            Prete p = pretes.get(i);
            if (p.tete().parent() != parent || !p.base().equals(base.gridPos())) continue;
            ServerLevel level = (ServerLevel) porteur.level();
            p.ship().setOwner(demande.owner(), demande.ownerName());
            if (!p.tete().nom().isEmpty()) p.ship().setCustomName(Component.literal(p.tete().nom()));
            if (!level.addFreshEntity(p.ship())) {
                Creatif.log("plan : partie mobile refusée par le niveau");
                return false;
            }
            JointHeadsAccess.sca$link(level, base, porteur, p.ship(), p.haut(), p.axe(), p.zero(), p.tete().valeur());
            posees++;
            var host = p.ship().blockEntityHost();
            if (host != null) for (var be : List.copyOf(host.blockEntities())) {
                if (be instanceof JointBaseBlockEntity b && !b.hasHead()) monter(i + 1, b, p.ship());
            }
            return true;
        }
        return false;
    }

    /** Grilles posées, dans l'ordre du plan (la coque puis ses parties), pour remettre les réglages. */
    static List<PoseReglages.Grille> grilles(Result.Printed pose, BlueprintData plan, AxisRotation rot) {
        List<PoseReglages.Grille> l = new ArrayList<>(List.of(new PoseReglages.Grille(pose.ship(), Plans.vue(plan, 0), rot)));
        // imprimées par SpaceCraft lui-même : tournées avec la coque
        for (int i = 0; i < pose.parts().size(); i++) l.add(new PoseReglages.Grille(pose.parts().get(i), Plans.vue(plan, i + 1), rot));
        PoseTetes c = EN_COURS.get();
        if (c != null) for (Prete p : c.pretes) l.add(new PoseReglages.Grille(p.ship(), p.tete().plan(), AxisRotation.IDENTITY));
        return l;
    }

    // ---- classes fermées de SpaceCraft ----

    /** BlueprintPrinter.Layout : mêmes contrôles des blocs d'une partie que pour la coque (complets, embarquables, d'un seul tenant). */
    private static final class Disposition {
        static Object construire(BlueprintData plan) throws ReflectiveOperationException {
            Class<?> k = Class.forName("com.spacecraft.blueprint.BlueprintPrinter$Layout");
            Constructor<?> n = k.getDeclaredConstructor(BlueprintData.class, int.class, BlueprintTransform.class);
            n.setAccessible(true);
            Object l = n.newInstance(plan, 0, new BlueprintTransform(BlockPos.ZERO, AxisRotation.IDENTITY, BlockPos.ZERO));
            Method build = k.getDeclaredMethod("build");
            build.setAccessible(true);
            Object refus = build.invoke(l);
            if (refus != null) return refus;
            var f = k.getDeclaredField("storage");
            f.setAccessible(true);
            return f.get(l);
        }
    }

    /** ArmClearance : la mesure de place que SpaceCraft fait pour un bras quand on désassemble. */
    private static final class Bras {
        static @Nullable BlockPos obstacle(ServerLevel level, ShipEntity ship, ShipTransform pose) throws ReflectiveOperationException {
            Class<?> k = Class.forName("com.spacecraft.ship.joint.ArmClearance");
            Constructor<?> n = k.getDeclaredConstructor(ServerLevel.class, Set.class);
            n.setAccessible(true);
            Method find = k.getDeclaredMethod("find", ShipEntity.class, ShipTransform.class);
            find.setAccessible(true);
            Object o = find.invoke(n.newInstance(level, Set.of()), ship, pose);
            if (o == null) return null;
            Method ou = o.getClass().getDeclaredMethod("blocking");
            ou.setAccessible(true);
            return ou.invoke(o) instanceof BlockPos p ? p : BlockPos.containing(pose.position().x(), pose.position().y(), pose.position().z());
        }
    }
}
