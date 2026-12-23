package fr.scaddons.creatif.reglages;

import com.spacecraft.access.AccessRules;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.logic.SensorBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.ActionList;
import com.spacecraft.logic.ActionListHolder;
import com.spacecraft.logic.ActionSlot;
import com.spacecraft.logic.ActionTarget;
import com.spacecraft.logic.CommonFields;
import com.spacecraft.logic.Construct;
import com.spacecraft.logic.ConstructResolver;
import com.spacecraft.logic.EventControllerBlockEntity;
import com.spacecraft.logic.GridIndexes;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.grid.ShipBlockEntityHost;
import com.spacecraft.ship.math.AxisRotation;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.mixin.BlueprintPrinterAccess;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import org.jspecify.annotations.Nullable;

/**
 * Remet les réglages d'un plan sur les blocs POSÉS : impression d'un coup (vaisseau entier) ou bloc par bloc
 * (projecteur). Les actions visent les blocs du nouveau vaisseau, jamais ceux de l'original. Aucun propriétaire n'est
 * touché : c'est SpaceCraft qui donne le bloc au poseur. Un programme est toujours posé à l'arrêt.
 */
public final class PoseReglages {
    private PoseReglages() {}

    /** « eteints » : capteurs et contrôleurs posés éteints, parce que le plan vient d'un autre joueur. */
    public record Bilan(int blocs, int programmes, int eteints) {
        static final Bilan RIEN = new Bilan(0, 0, 0);

        public void dire(@Nullable Player joueur) {
            if (!(joueur instanceof ServerPlayer p)) return;
            if (programmes > 0) p.sendSystemMessage(Component.translatableWithFallback("message.sc_creatif.plan.programs_stopped",
                "Plan : %s programme(s) posé(s) à l'arrêt. Lis-les, puis lance-les depuis leur bloc programmable.", programmes));
            if (eteints > 0) p.sendSystemMessage(Component.translatableWithFallback("message.sc_creatif.plan.sensors_off",
                "Plan d'un autre joueur : %s capteur(s) ou contrôleur(s) posé(s) éteint(s). Vérifie leurs actions, puis allume-les.", eteints));
        }
    }

    // ---- impression ----

    public static Bilan vaisseau(ShipEntity ship, BlueprintData plan, BlueprintPrinter.Placement placement, @Nullable UUID poseur, @Nullable String nom) {
        Reglages r = Reglages.de(plan);
        ShipBlockEntityHost host = ship.blockEntityHost();
        if (r == null || host == null) return Bilan.RIEN;
        AxisRotation rot = placement.rotation();
        BoundingBox tourne = BlueprintPrinterAccess.sca$rotatedBox(plan.bounds(), rot);
        List<Reglages.Entree> entrees = new ArrayList<>();
        List<SEBlockEntity> blocs = new ArrayList<>();
        Long2LongOpenHashMap ids = new Long2LongOpenHashMap();
        for (Reglages.Entree e : r.entrees()) {
            BlockPos p = e.position();
            SEBlockEntity be = bloc(host.context(), plan, p, BlueprintPrinterAccess.sca$toLocal(p.getX(), p.getY(), p.getZ(), tourne, rot));
            if (be == null) continue;
            entrees.add(e);
            blocs.add(be);
            if (e.numero() != 0) ids.put(e.numero(), be.blockId()); // identifiant neuf, tiré par SpaceCraft
        }
        boolean inconnu = inconnu(ship.level(), plan, poseur, nom);
        int programmes = 0, eteints = 0;
        for (int i = 0; i < blocs.size(); i++) {
            CompoundTag d = preparer(entrees.get(i).donnees(), rot, ids::get);
            boolean eteint = inconnu && mefiance(blocs.get(i), d);
            if (!charger(blocs.get(i), d)) continue;
            if (d.contains("source")) programmes++;
            if (eteint) eteints++;
        }
        GridIndexes.invalidateGridsOf(blocs);
        return new Bilan(blocs.size(), programmes, eteints);
    }

    // ---- projecteur ----

    /** Un bloc vient d'être posé d'après une projection (à la main, placer != null, ou par une soudeuse). */
    public static Bilan projete(GridContext ctx, BlockPos pos, ProjectorBlockEntity projecteur, BlueprintTransform tr, @Nullable Player poseur) {
        BlueprintData plan = projecteur.plan();
        Reglages r = plan == null ? null : Reglages.de(plan);
        if (r == null) return Bilan.RIEN;
        BlockPos dansPlan = tr.toPlan(pos);
        Reglages.Entree e = r.en(dansPlan.asLong());
        SEBlockEntity be = e == null ? null : bloc(ctx, plan, dansPlan, pos);
        if (be == null) return Bilan.RIEN;
        CompoundTag d = preparer(e.donnees(), tr.rotation(), numero -> {
            Reglages.Entree cible = r.numero((int) numero);
            SEBlockEntity vise = cible == null ? null : bloc(ctx, plan, cible.position(), tr.toGrid(cible.position()));
            // pas encore construit : identifiant qui ne mène nulle part, raccordé quand le bloc arrivera
            return vise != null ? vise.blockId() : CommonFields.drawId(ThreadLocalRandom.current()::nextLong);
        });
        if (!ctx.isShip() && poseur != null && !poseur.getUUID().equals(AccessRules.ownerOf(projecteur))) {
            // au sol, le bloc appartient au poseur : le plan d'un autre n'agit pas avec ses droits
            FiltreReglages.ACTIFS.forEach(d::remove);
        }
        boolean eteint = inconnu(ctx.level(), plan, AccessRules.ownerOf(projecteur), AccessRules.ownerNameOf(projecteur)) && mefiance(be, d);
        boolean remis = charger(be, d);
        List<SEBlockEntity> changes = new ArrayList<>(List.of(be));
        if (e.numero() != 0) raccorder(ctx, plan, r, tr, e.numero(), be, projecteur, changes);
        GridIndexes.invalidateGridsOf(changes);
        return remis ? new Bilan(1, d.contains("source") ? 1 : 0, eteint ? 1 : 0) : Bilan.RIEN;
    }

    /** Les blocs déjà posés qui attendaient celui-ci : leur cible morte devient ce bloc. Une action changée depuis n'est pas touchée. */
    private static void raccorder(GridContext ctx, BlueprintData plan, Reglages r, BlueprintTransform tr, int numero, SEBlockEntity neuf,
                                  ProjectorBlockEntity projecteur, List<SEBlockEntity> changes) {
        Construct construct = ConstructResolver.resolve(ctx);
        ActionTarget voulu = new ActionTarget.BlockRef(numero);
        ActionTarget reel = new ActionTarget.BlockRef(neuf.blockId());
        for (Reglages.Entree e : r.citants(numero)) {
            SEBlockEntity be = bloc(ctx, plan, e.position(), tr.toGrid(e.position()));
            if (be == null || !ctx.isShip() && be.placer() != null && !Objects.equals(be.placer(), AccessRules.ownerOf(projecteur))) continue;
            boolean change = false;
            if (be instanceof ActionListHolder h) {
                for (String cle : e.donnees().keySet()) {
                    int n = rangListe(cle);
                    if (n < 0 || n >= h.actionListCount()) continue;
                    ActionList prevue = liste(e.donnees().get(cle)), actuelle = h.actionList(n);
                    for (int k = 0; k < ActionList.SIZE; k++) {
                        ActionSlot p = prevue.get(k).orElse(null), a = actuelle.get(k).orElse(null);
                        if (p != null && a != null && p.target().equals(voulu) && p.actionId().equals(a.actionId()) && morte(construct, a.target())) {
                            actuelle = actuelle.with(k, Optional.of(a.withTarget(reel)));
                            change = true;
                        }
                    }
                    if (change) h.setActionList(n, actuelle);
                }
            }
            if (be instanceof EventControllerBlockEntity ev && e.donnees().get("targets") instanceof Tag t) {
                List<ActionTarget> prevues = cibles(t), actuelles = new ArrayList<>(ev.targets());
                boolean c = false;
                for (int k = 0; k < Math.min(prevues.size(), actuelles.size()); k++) {
                    if (prevues.get(k).equals(voulu) && morte(construct, actuelles.get(k))) {
                        actuelles.set(k, reel);
                        c = true;
                    }
                }
                if (c) {
                    while (!ev.targets().isEmpty()) ev.removeTarget(0);
                    actuelles.forEach(ev::addTarget);
                    change = true;
                }
            }
            if (change) changes.add(be);
        }
    }

    private static boolean morte(Construct construct, ActionTarget t) {
        return t instanceof ActionTarget.BlockRef b && construct.find(b.blockId()) == null;
    }

    /** Rang d'une liste d'actions dans son bloc (ordre de SpaceCraft), -1 si ce n'en est pas une. */
    private static int rangListe(String cle) {
        return switch (cle) {
            case "toolbar", "actions", "on_met", "on_detect", "button_0" -> 0;
            case "on_cleared", "on_lost", "button_1" -> 1;
            case "button_2" -> 2;
            case "button_3" -> 3;
            default -> -1;
        };
    }

    private static ActionList liste(@Nullable Tag t) {
        return t == null ? ActionList.EMPTY : ActionList.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, t).result().orElse(ActionList.EMPTY);
    }

    private static List<ActionTarget> cibles(Tag t) {
        return ActionList.lenientList(ActionTarget.CODEC).parse(net.minecraft.nbt.NbtOps.INSTANCE, t).result().orElse(List.of());
    }

    // ---- commun ----

    /** Le bloc posé en « grille », s'il est bien celui du plan. */
    private static @Nullable SEBlockEntity bloc(GridContext ctx, BlueprintData plan, BlockPos dansPlan, BlockPos grille) {
        BlockEntity be = ctx.getBlockEntity(grille);
        return be instanceof SEBlockEntity se && Reglages.concerne(se)
            && Plans.stockage(plan).getBlockState(dansPlan).is(se.getBlockState().getBlock()) ? se : null;
    }

    /** Plan fait par quelqu'un d'autre que le poseur (ni lui, ni sa faction). Un auteur peut être écrit à la main dans un fichier. */
    private static boolean inconnu(Level level, BlueprintData plan, @Nullable UUID poseur, @Nullable String nom) {
        return plan.author() == null || poseur == null || !AccessRules.ownersAllied(level, poseur, nom, plan.author(), plan.authorName());
    }

    /**
     * Plan d'un autre : ce qui se déclenche TOUT SEUL ne part pas avec les droits du poseur. Capteur et contrôleur sont
     * posés éteints (vrai = éteint ici), une tourelle ne vise ni joueurs ni vaisseaux. Boutons et siège restent prêts.
     */
    private static boolean mefiance(SEBlockEntity be, CompoundTag d) {
        d.remove("target_players");
        d.remove("target_ships");
        if (!(be instanceof SensorBlockEntity || be instanceof EventControllerBlockEntity)) return false;
        boolean agit = d.contains("actions") || d.contains("on_met") || d.contains("on_cleared") || d.contains("on_detect") || d.contains("on_lost");
        if (!agit || !d.getBooleanOr("enabled", true)) return false;
        d.putBoolean("enabled", false);
        return true;
    }

    private static CompoundTag preparer(CompoundTag donnees, AxisRotation rot, LongUnaryOperator ref) {
        CompoundTag d = FiltreReglages.filtrer(donnees, ref);
        if (d.contains("hx") && d.contains("hy") && d.contains("hz")) { // champ de gravité : dimensions selon les axes de la grille
            BlockPos t = rot.apply(d.getIntOr("hx", 1), d.getIntOr("hy", 1), d.getIntOr("hz", 1));
            d.putInt("hx", Math.abs(t.getX()));
            d.putInt("hy", Math.abs(t.getY()));
            d.putInt("hz", Math.abs(t.getZ()));
        }
        if (d.contains("source")) d.putBoolean("stopped", true);
        return d;
    }

    /** Ajoute les réglages aux données actuelles du bloc (contenu, énergie et propriétaire restent) et le recharge. */
    private static boolean charger(SEBlockEntity be, CompoundTag reglages) {
        if (reglages.isEmpty() || be.getLevel() == null) return false;
        CompoundTag avant = be.saveCustomOnly(be.getLevel().registryAccess());
        CompoundTag apres = avant.copy();
        for (String cle : reglages.keySet()) {
            Tag t = reglages.get(cle);
            if (t instanceof CompoundTag enfant && apres.get(cle) instanceof CompoundTag la) {
                for (String k : enfant.keySet()) la.put(k, enfant.get(k));
            } else {
                apres.put(cle, t);
            }
        }
        try {
            relire(be, apres);
            // SpaceCraft ne borne les butées que depuis son écran : un plan trafiqué sortirait un piston de sa course
            if (be instanceof JointBaseBlockEntity j) j.setLimits(j.lower(), j.upper());
            return true;
        } catch (RuntimeException e) {
            Creatif.log("plan : réglages refusés par " + be.getBlockState() + " (" + e + ")");
            relire(be, avant);
            return false;
        }
    }

    private static void relire(SEBlockEntity be, CompoundTag tag) {
        // valeurs douteuses ignorées en silence : un plan trafiqué ne doit pas remplir le journal
        be.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, be.getLevel().registryAccess(), tag));
        be.setChanged();
        GridContext ctx = be.gridContext();
        if (ctx != null) ctx.syncBlockEntity(be.gridPos());
    }
}
