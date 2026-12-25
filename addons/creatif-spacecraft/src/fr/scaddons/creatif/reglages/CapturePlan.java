package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintSettings;
import com.spacecraft.content.block.FacingRollBlock;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.mech.JointBaseBlock;
import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.dock.LocalTransform;
import com.spacecraft.ship.joint.JointAxis;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.mixin.BlueprintDataAccess;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/**
 * Vaisseau enregistré en plan : ce que SpaceCraft n'y met pas (parties mobiles, réglages, contenus) est ajouté, puis scellé.
 * Un plan trop lourd pour l'envoi perd d'abord ses contenus, ensuite ses parties mobiles, et le joueur le lit.
 */
public final class CapturePlan {
    private CapturePlan() {}

    public static void completer(ServerPlayer p, ShipEntity ship, BlueprintData plan) {
        List<Reglages.Grille> grilles = new ArrayList<>();
        List<Tetes.Tete> tetes = new ArrayList<>();
        grilles.add(new Reglages.Grille(ship, plan, BlueprintDataAccess.sca$bornes(ship.getStorage()), p.getUUID().equals(ship.owner())));
        int perdues = suivre(p, grilles, tetes);

        BlueprintSettings.Limits limites = BlueprintSettings.Limits.current();
        int blocs = grilles.stream().mapToInt(g -> g.plan().blockCount()).sum(), sections = grilles.stream().mapToInt(g -> g.plan().sectionCount()).sum();
        boolean avecTetes = blocs <= limites.maxBlocks() && sections <= limites.maxSections();
        Reglages.Copie copie = remplir(p, plan, grilles, avecTetes ? tetes : List.of(), true);
        boolean contenus = true;
        if (tropLourd(plan)) {
            contenus = false;
            copie = remplir(p, plan, grilles, avecTetes ? tetes : List.of(), false);
        }
        if (avecTetes && !tetes.isEmpty() && tropLourd(plan)) {
            avecTetes = false;
            copie = remplir(p, plan, grilles, List.of(), false);
        }

        if (avecTetes && !tetes.isEmpty()) {
            dire(p, "heads", "Plan : %s partie(s) mobile(s) gardée(s) avec le vaisseau (%s blocs). Seul le Blueprint créatif les repose.",
                tetes.size(), Tetes.de(plan).blocs());
        }
        if (!avecTetes && !tetes.isEmpty()) {
            dire(p, "heads_too_big", "Plan : trop gros avec ses %s partie(s) mobile(s), elles ne sont PAS dans le plan.", tetes.size());
        }
        if (perdues > 0) dire(p, "heads_lost", "Plan : %s partie(s) mobile(s) pas gardée(s) (pas à toi, trop loin ou mal montée(s)).", perdues);
        if (estPartieMobile(ship)) dire(p, "head_target", "Plan : tu as visé une partie mobile. Pour garder tout le vaisseau, vise sa coque.");
        int amarres = (int) grilles.stream().flatMap(g -> g.ship().dock().links().stream()).filter(l -> l.kind() != DockLink.Kind.JOINT).count();
        if (amarres > 0) dire(p, "docked", "Plan : %s liaison(s) d'amarrage pas gardée(s) : un vaisseau amarré n'est pas dans le plan.", amarres);
        if (copie.perdues() > 0) dire(p, "lost_targets", "Plan : %s action(s) visaient un bloc hors de ce vaisseau, elles ne sont pas gardées.", copie.perdues());
        if (copie.perdues() < 0) dire(p, "too_big", "Plan : trop de réglages pour un seul plan. Les blocs sont enregistrés, pas leurs réglages.");
        if (!contenus) dire(p, "contents_too_big", "Plan : trop lourd avec ce que contiennent les blocs, les contenus n'y sont pas.");
        if (copie.prive()) dire(p, "private", "Plan : il garde aussi contenus, mémoires de programmes et points de route. Eux ne reviennent que "
            + "pour toi, mais ils sont écrits dans le fichier : penses-y avant de le partager.");
    }

    static void dire(ServerPlayer p, String cle, String texte, Object... args) {
        p.sendSystemMessage(Component.translatableWithFallback("message.sc_creatif.plan." + cle, texte, args));
    }

    private static Reglages.Copie remplir(ServerPlayer p, BlueprintData plan, List<Reglages.Grille> grilles, List<Tetes.Tete> tetes, boolean contenus) {
        Tetes.ranger(plan, tetes.isEmpty() ? null : new Tetes(tetes, null));
        Reglages.Copie c = Reglages.capturer(tetes.isEmpty() ? grilles.subList(0, 1) : grilles, contenus);
        Signature.signer(plan, p.getUUID());
        return c;
    }

    private static boolean tropLourd(BlueprintData plan) {
        try {
            BlueprintFiles.encodeTransfer(plan);
            return false;
        } catch (IOException e) {
            return true;
        }
    }

    private static boolean estPartieMobile(ShipEntity ship) {
        return ship.dock().links().stream().anyMatch(l -> l.kind() == DockLink.Kind.JOINT && l.joint() != null && !l.joint().base());
    }

    /** Les têtes montées sur les bases du vaisseau, puis sur celles de ces têtes. Renvoie combien n'ont pas pu être gardées. */
    private static int suivre(ServerPlayer p, List<Reglages.Grille> grilles, List<Tetes.Tete> tetes) {
        Set<UUID> vus = new HashSet<>(Set.of(grilles.getFirst().ship().getUUID()));
        BlueprintData coque = grilles.getFirst().plan();
        int perdues = 0;
        for (int g = 0; g < grilles.size(); g++) {
            Reglages.Grille porteur = grilles.get(g);
            for (DockLink lien : List.copyOf(porteur.ship().dock().links())) {
                if (lien.kind() != DockLink.Kind.JOINT || lien.joint() == null || !lien.joint().base()) continue;
                UUID id = lien.other().shipOrNull();
                if (id == null || !vus.add(id)) continue;
                try {
                    Reglages.Grille neuve = null;
                    Tetes.Tete tete = null;
                    if (tetes.size() < Tetes.MAX && p.level().getEntity(id) instanceof ShipEntity s && !s.isRemoved() && !s.isUnreadable()
                        && !s.getStorage().isEmpty() && ShipOwnership.mayModify(p, s)) {
                        BlueprintData plan = BlueprintData.capture(UUID.randomUUID(), "", coque.author(), coque.authorName(), coque.created(),
                            s.getStorage(), etat -> false);
                        neuve = new Reglages.Grille(s, plan, BlueprintDataAccess.sca$bornes(s.getStorage()), p.getUUID().equals(s.owner()));
                        tete = tete(g, porteur, lien, neuve);
                    }
                    if (tete == null) {
                        perdues++;
                        continue;
                    }
                    grilles.add(neuve);
                    tetes.add(tete);
                } catch (RuntimeException e) {
                    Creatif.log("plan : partie mobile non copiée (" + e + ")");
                    perdues++;
                }
            }
        }
        return perdues;
    }

    private static Tetes.@Nullable Tete tete(int parent, Reglages.Grille porteur, DockLink lien, Reglages.Grille tete) {
        BlockPos base = lien.selfPos().offset(-porteur.box().minX(), -porteur.box().minY(), -porteur.box().minZ());
        BlockPos haut = lien.otherPos().offset(-tete.box().minX(), -tete.box().minY(), -tete.box().minZ());
        BlockState etat = porteur.plan().getBlockState(base);
        if (!(etat.getBlock() instanceof JointBaseBlock b)) return null;
        var host = porteur.ship().blockEntityHost();
        if (host == null || !(host.context().getBlockEntity(lien.selfPos()) instanceof JointBaseBlockEntity be)) return null;
        // axe du lien contre axe d'usine : une fusion ou un rattachement peut l'avoir retourné, le sens des réglages en dépend
        JointAxis reel = lien.joint().axis(), usine = JointAxis.spawn(b.kind(), lien.selfPos(), SEBlock.facing(etat), FacingRollBlock.roll(etat));
        double sens = reel.axis().dot(usine.axis());
        Vector3d ecart = new Vector3d(reel.origin()).sub(usine.origin());
        ecart.fma(-ecart.dot(usine.axis()), usine.axis());
        if (Math.abs(sens) < 0.9999 || ecart.length() > 0.01) return null;
        LocalTransform zero = decale(porteur.box(), -1).compose(lien.joint().headToBaseZero(lien.transform())).compose(decale(tete.box(), 1));
        String nom = tete.ship().getCustomName() == null ? "" : com.spacecraft.gps.GpsNames.sanitize(tete.ship().getCustomName().getString());
        return Tetes.borner(new Tetes.Tete(parent, base, haut, be.turnValue(), zero, sens < 0, nom, tete.plan()), porteur.plan());
    }

    /** Passage du plan au vaisseau (+1) ou du vaisseau au plan (-1) : le plan commence au coin de la boîte. */
    private static LocalTransform decale(BoundingBox box, int sens) {
        Vector3dc t = new Vector3d(sens * box.minX(), sens * box.minY(), sens * box.minZ());
        return new LocalTransform(new Quaterniond(), t);
    }
}
