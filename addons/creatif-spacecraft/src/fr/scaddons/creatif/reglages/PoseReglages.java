package fr.scaddons.creatif.reglages;

import com.spacecraft.access.AccessRules;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.life.GasTankBlockEntity;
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
import fr.scaddons.creatif.mixin.BlueprintFilesAccess;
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
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import org.jspecify.annotations.Nullable;

/**
 * Remet les réglages d'un plan sur les blocs POSÉS : impression d'un coup (vaisseau entier) ou bloc par bloc
 * (projecteur). Les actions visent les blocs du nouveau vaisseau, jamais ceux de l'original. Aucun propriétaire n'est
 * touché : c'est SpaceCraft qui donne le bloc au poseur. Un programme est posé à l'arrêt, sauf
 * sur un plan prouvé comme venant du poseur ({@link Confiance}).
 */
public final class PoseReglages {
    private PoseReglages() {}

    /** Une grille posée et le plan dont elle vient. */
    record Grille(ShipEntity ship, BlueprintData plan, AxisRotation rot) {}

    /** Vrai pendant la pose par le Blueprint créatif : seul chemin qui remet les contenus. */
    private static final ThreadLocal<Boolean> BLUEPRINT_CREATIF = ThreadLocal.withInitial(() -> false);

    public static <T> T avecContenus(java.util.function.Supplier<T> pose) {
        BLUEPRINT_CREATIF.set(true);
        try {
            return pose.get();
        } finally {
            BLUEPRINT_CREATIF.remove();
        }
    }

    /**
     * « eteints » : capteurs et contrôleurs posés éteints, plan pas prouvé comme venant du poseur. routes : pilotes automatiques avec
     * leurs points. sansContenus : contenus gardés dans le plan et non remis. aConfirmer : plan au nom du poseur, sans preuve.
     */
    public record Bilan(int blocs, int programmes, int eteints, int routes, int sansContenus, @Nullable UUID aConfirmer) {
        static final Bilan RIEN = new Bilan(0, 0, 0, 0, 0, null);

        public void dire(@Nullable Player joueur) {
            if (!(joueur instanceof ServerPlayer p)) return;
            if (programmes > 0) CapturePlan.dire(p, "programs_stopped",
                "Plan : %s programme(s) posé(s) à l'arrêt. Lis-les, puis lance-les depuis leur bloc programmable.", programmes);
            if (eteints > 0) CapturePlan.dire(p, "sensors_off",
                "Plan pas reconnu comme le tien : %s capteur(s) ou contrôleur(s) posé(s) éteint(s). Vérifie leurs actions, puis allume-les.", eteints);
            if (routes > 0) CapturePlan.dire(p, "route_kept",
                "Plan : %s pilote(s) automatique(s) avec leurs points de route. Ils visent toujours les mêmes endroits du monde : vérifie-les avant de lancer.", routes);
            if (sansContenus > 0) CapturePlan.dire(p, "contents_creative",
                "Plan : le contenu de %s bloc(s) n'est pas remis. Il revient seulement en mode créatif, avec le Blueprint créatif.", sansContenus);
            if (aConfirmer != null) {
                String commande = "/sccreatifplan " + aConfirmer;
                p.sendSystemMessage(Component.translatableWithFallback("message.sc_creatif.plan.confirm",
                    "Ce plan est à ton nom, mais rien ne prouve ici qu'il vient de toi. S'il est bien à toi, ").append(
                    Component.translatableWithFallback("message.sc_creatif.plan.confirm_button", "[clique ici puis repose-le]").withStyle(st -> st
                        .withColor(net.minecraft.ChatFormatting.LIGHT_PURPLE).withUnderlined(true)
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(commande)))));
            }
        }
    }

    // ---- impression ----

    /** « plan » : le plan entier (celui de la coque), qui porte l'auteur et le sceau. */
    public static Bilan vaisseau(ShipEntity coque, BlueprintData plan, BlueprintPrinter.Placement placement, BlueprintPrinter.Request demande) {
        List<Grille> grilles = PoseTetes.grilles(coque, plan, placement.rotation());
        List<Reglages.Entree> entrees = new ArrayList<>();
        List<SEBlockEntity> blocs = new ArrayList<>();
        List<Grille> chez = new ArrayList<>();
        Long2LongOpenHashMap ids = new Long2LongOpenHashMap();
        for (Grille g : grilles) {
            Reglages r = Reglages.de(g.plan());
            ShipBlockEntityHost host = g.ship().blockEntityHost();
            if (r == null || host == null || g.ship().isRemoved()) continue;
            BoundingBox tourne = BlueprintPrinterAccess.sca$rotatedBox(g.plan().bounds(), g.rot());
            for (Reglages.Entree e : r.entrees()) {
                BlockPos p = e.position();
                SEBlockEntity be = bloc(host.context(), g.plan(), p, BlueprintPrinterAccess.sca$toLocal(p.getX(), p.getY(), p.getZ(), tourne, g.rot()));
                if (be == null) continue;
                entrees.add(e);
                blocs.add(be);
                chez.add(g);
                if (e.numero() != 0) ids.put(e.numero(), be.blockId()); // identifiant neuf, tiré par SpaceCraft
            }
        }
        if (blocs.isEmpty()) return Bilan.RIEN;
        Confiance confiance = Confiance.de(grilles.getFirst().ship().level(), plan, demande.owner(), demande.ownerName());
        boolean contenus = confiance == Confiance.SIEN && BLUEPRINT_CREATIF.get() && demande.actor() != null && demande.actor().isCreative();
        int programmes = 0, eteints = 0, routes = 0, sansContenus = 0;
        boolean prive = false;
        for (int i = 0; i < blocs.size(); i++) {
            Reglages.Entree e = entrees.get(i);
            Grille g = chez.get(i);
            CompoundTag d = preparer(e, g.rot(), ids::get, confiance, SEBlock.facing(g.plan().getBlockState(e.position())));
            boolean eteint = confiance == Confiance.AUTRE && mefiance(blocs.get(i), d);
            if (contenus) contenus(d, e.contenus());
            else if (!e.contenus().isEmpty()) sansContenus++;
            prive |= !e.etats().isEmpty() || !e.contenus().isEmpty() || eteint;
            if (!charger(blocs.get(i), d)) continue;
            if (d.contains("source") && d.getBooleanOr("stopped", false) && (confiance != Confiance.SIEN || !e.etats().contains("stopped"))) programmes++;
            if (d.get("autopilot") instanceof CompoundTag a && a.contains("points")) routes++;
            if (eteint) eteints++;
        }
        GridIndexes.invalidateGridsOf(blocs);
        UUID aConfirmer = null;
        if (confiance == Confiance.AUTRE) {
            sansContenus = 0; // le plan d'un autre : rien à promettre
            if (prive && demande.owner().equals(plan.author())) {
                Confiance.proposer(plan, demande.owner());
                aConfirmer = plan.id();
            }
        }
        return new Bilan(blocs.size(), programmes, eteints, routes, confiance == Confiance.SIEN ? sansContenus : 0, aConfirmer);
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
        Confiance confiance = Confiance.de(ctx.level(), plan, AccessRules.ownerOf(projecteur), AccessRules.ownerNameOf(projecteur));
        CompoundTag d = preparer(e, tr.rotation(), numero -> {
            Reglages.Entree cible = r.numero((int) numero);
            if (cible == null) return 0L; // sur une partie mobile, que le projecteur ne construit pas
            SEBlockEntity vise = bloc(ctx, plan, cible.position(), tr.toGrid(cible.position()));
            // pas encore construit : identifiant qui ne mène nulle part, raccordé quand le bloc arrivera
            return vise != null ? vise.blockId() : CommonFields.drawId(ThreadLocalRandom.current()::nextLong);
        }, confiance, SEBlock.facing(plan.getBlockState(dansPlan)));
        if (!ctx.isShip() && poseur != null && !poseur.getUUID().equals(AccessRules.ownerOf(projecteur))) {
            // au sol, le bloc appartient au poseur : le plan d'un autre n'agit pas avec ses droits
            FiltreReglages.ACTIFS.forEach(d::remove);
        }
        boolean eteint = confiance == Confiance.AUTRE && mefiance(be, d);
        boolean remis = charger(be, d);
        List<SEBlockEntity> changes = new ArrayList<>(List.of(be));
        if (e.numero() != 0) raccorder(ctx, plan, r, tr, e.numero(), be, projecteur, changes);
        GridIndexes.invalidateGridsOf(changes);
        return remis ? new Bilan(1, d.contains("source") && d.getBooleanOr("stopped", false) ? 1 : 0, eteint ? 1 : 0, 0, 0, null) : Bilan.RIEN;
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

    /** Réglages d'un bloc prêts à charger. Ce qui agit seul ou parle du monde de l'auteur ne revient que sur son propre plan. */
    private static CompoundTag preparer(Reglages.Entree e, AxisRotation rot, LongUnaryOperator ref, Confiance confiance, Direction face) {
        CompoundTag d = FiltreReglages.filtrer(e.donnees(), ref);
        if (d.contains("hx") && d.contains("hy") && d.contains("hz")) { // champ de gravité : dimensions selon les axes de la grille
            BlockPos t = rot.apply(d.getIntOr("hx", 1), d.getIntOr("hy", 1), d.getIntOr("hz", 1));
            d.putInt("hx", Math.abs(t.getX()));
            d.putInt("hy", Math.abs(t.getY()));
            d.putInt("hz", Math.abs(t.getZ()));
        }
        if (d.contains("source")) d.putBoolean("stopped", true);
        if (confiance != Confiance.SIEN) return d;
        CompoundTag x = FiltreReglages.etats(e.etats(), ref);
        if (x.contains(ProjectorBlockEntity.BLUEPRINT_KEY)) x = ProjectorBlockEntity.rotated(x, face, rot);
        for (String cle : x.keySet()) {
            if (d.get(cle) instanceof CompoundTag la && x.get(cle) instanceof CompoundTag c) c.keySet().forEach(k -> la.put(k, c.get(k)));
            else d.put(cle, x.get(cle));
        }
        return d;
    }

    /** Contenus : une pile d'objets ne dépasse jamais la taille normale de sa sorte. */
    private static void contenus(CompoundTag d, CompoundTag contenus) {
        CompoundTag c = FiltreReglages.contenus(contenus);
        if (c.get("Items") instanceof ListTag l) {
            for (Tag t : l) {
                if (!(t instanceof CompoundTag o)) continue;
                Identifier id = Identifier.tryParse(o.getStringOr("id", ""));
                if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) continue;
                int max = BuiltInRegistries.ITEM.getValue(id).getDefaultMaxStackSize();
                if (o.getIntOr("count", 1) > max) o.putInt("count", max);
            }
        }
        for (String cle : c.keySet()) d.put(cle, c.get(cle));
    }

    /** SpaceCraft relit ces quantités sans les borner à la capacité du bloc. */
    private static final double GLACE_MAX = 300.0; // ce que montre la jauge du générateur

    private static void borner(SEBlockEntity be, CompoundTag d) {
        if (be instanceof GasTankBlockEntity g && d.contains("litres")) d.putDouble("litres", Math.min(d.getDoubleOr("litres", 0), g.capacity()));
        if (d.contains("ice_reserve")) d.putDouble("ice_reserve", Math.min(d.getDoubleOr("ice_reserve", 0), GLACE_MAX));
    }

    /** Le plan d'un projecteur est relu comme un fichier (mêmes contrôles), avec ses propres réglages. */
    private static void projecteur(ProjectorBlockEntity be, CompoundTag d) {
        if (!(d.get(ProjectorBlockEntity.BLUEPRINT_KEY) instanceof CompoundTag t)) return;
        d.remove(ProjectorBlockEntity.BLUEPRINT_KEY);
        BlockPos decalage = d.read(ProjectorBlockEntity.OFFSET_KEY, BlockPos.CODEC).orElse(BlockPos.ZERO);
        int tour = d.getIntOr(ProjectorBlockEntity.ROTATION_KEY, 0);
        d.remove(ProjectorBlockEntity.OFFSET_KEY);
        d.remove(ProjectorBlockEntity.ROTATION_KEY);
        try {
            be.setPlan(BlueprintFilesAccess.sca$decode(t, com.spacecraft.blueprint.BlueprintSettings.Limits.current()).data());
            be.setOffset(decalage);
            be.setRotationIndex(tour);
        } catch (java.io.IOException | RuntimeException e) {
            Creatif.log("plan : contenu d'un projecteur refusé (" + e.getMessage() + ")");
        }
    }

    /** Ajoute les réglages aux données actuelles du bloc (contenu, énergie et propriétaire restent) et le recharge. */
    private static boolean charger(SEBlockEntity be, CompoundTag reglages) {
        if (reglages.isEmpty() || be.getLevel() == null) return false;
        if (be instanceof ProjectorBlockEntity proj) projecteur(proj, reglages);
        borner(be, reglages);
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
