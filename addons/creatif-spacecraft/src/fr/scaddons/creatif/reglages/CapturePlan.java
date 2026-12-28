package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintPart;
import com.spacecraft.content.block.FacingRollBlock;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.mech.JointBase;
import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.joint.JointAxis;
import com.spacecraft.ship.joint.JointKind;
import com.spacecraft.ship.math.AxisRotation;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Vaisseau enregistré en plan : SpaceCraft met les blocs, parties mobiles comprises ; on ajoute réglages, contenus et violet, puis on scelle.
 * Un plan trop lourd pour l'envoi perd d'abord ses contenus, ensuite ses réglages, et le joueur le lit.
 */
public final class CapturePlan {
    private CapturePlan() {}

    public static void completer(ServerPlayer p, ShipEntity ship, BlueprintData plan) {
        List<Reglages.Grille> grilles = grilles(p, ship, plan);
        Reglages.Copie copie = remplir(p, plan, grilles, true);
        boolean contenus = true, trop = false;
        if (tropLourd(plan)) {
            contenus = false;
            copie = remplir(p, plan, grilles, false);
            if (tropLourd(plan)) { // les blocs, eux, sont à SpaceCraft : on ne retire que nos ajouts
                trop = true;
                for (BlueprintData g : Plans.vues(plan)) Reglages.ranger(g, null);
                Signature.signer(plan, p.getUUID());
            }
        }

        if (estPartieMobile(ship)) dire(p, "head_target", "Plan : tu as visé une partie mobile. Pour garder tout le vaisseau, vise sa coque.");
        int amarres = (int) grilles.stream().flatMap(g -> g.ship().dock().links().stream()).filter(l -> l.kind() != DockLink.Kind.JOINT).count();
        if (amarres > 0) dire(p, "docked", "Plan : %s liaison(s) d'amarrage pas gardée(s) : un vaisseau amarré n'est pas dans le plan.", amarres);
        if (trop || copie.perdues() < 0) dire(p, "too_big", "Plan : trop de réglages pour un seul plan. Les blocs sont enregistrés, pas leurs réglages.");
        else if (copie.perdues() > 0) dire(p, "lost_targets", "Plan : %s action(s) visaient un bloc hors de ce vaisseau, elles ne sont pas gardées.", copie.perdues());
        if (!contenus) dire(p, "contents_too_big", "Plan : trop lourd avec ce que contiennent les blocs, les contenus n'y sont pas.");
        if (copie.prive() && !trop) dire(p, "private", "Plan : il garde aussi contenus, mémoires de programmes et points de route. Eux ne reviennent que "
            + "pour toi, mais ils sont écrits dans le fichier : penses-y avant de le partager.");
    }

    static void dire(ServerPlayer p, String cle, String texte, Object... args) {
        p.sendSystemMessage(Component.translatableWithFallback("message.sc_creatif.plan." + cle, texte, args));
    }

    private static Reglages.Copie remplir(ServerPlayer p, BlueprintData plan, List<Reglages.Grille> grilles, boolean contenus) {
        Reglages.Copie c = Reglages.capturer(grilles, contenus);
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

    /**
     * La coque, puis le vaisseau de chaque partie mobile que SpaceCraft vient de mettre dans le plan : on refait son chemin, de base en tête,
     * pour savoir d'où vient chacune et comment elle a été tournée. Une partie pas retrouvée garde ses blocs, sans réglages.
     */
    private static List<Reglages.Grille> grilles(ServerPlayer p, ShipEntity ship, BlueprintData plan) {
        List<BlueprintPart> parties = plan.parts();
        Reglages.Grille[] parRang = new Reglages.Grille[parties.size() + 1];
        parRang[0] = Reglages.Grille.de(ship, Plans.vue(plan, 0), AxisRotation.IDENTITY, p.getUUID().equals(ship.owner()));
        for (int i = 1; i < parRang.length; i++) {
            BlueprintPart partie = parties.get(i - 1);
            Reglages.Grille porteur = parRang[partie.parent()];
            if (porteur == null) continue;
            try {
                parRang[i] = partie(p, porteur, partie, Plans.vue(plan, i));
            } catch (RuntimeException e) {
                Creatif.log("plan : réglages d'une partie mobile non copiés (" + e + ")");
            }
        }
        List<Reglages.Grille> l = new ArrayList<>();
        for (Reglages.Grille g : parRang) if (g != null) l.add(g);
        return l;
    }

    private static Reglages.@Nullable Grille partie(ServerPlayer p, Reglages.Grille porteur, BlueprintPart partie, BlueprintData vue) {
        for (DockLink lien : List.copyOf(porteur.ship().dock().links())) {
            if (lien.kind() != DockLink.Kind.JOINT || lien.joint() == null || !lien.joint().base() || !porteur.dansPlan(lien.selfPos()).equals(partie.base())) continue;
            UUID id = lien.other().shipOrNull();
            if (id == null || !(porteur.ship().level() instanceof ServerLevel level) || !(level.getEntity(id) instanceof ShipEntity s) || s.isRemoved()
                || s.isUnreadable() || s.getStorage().isEmpty()) continue;
            AxisRotation rot = porteur.rot().compose(AxisRotation.nearest(lien.joint().headToBaseZero(lien.transform()).rotation()));
            Reglages.Grille g = Reglages.Grille.de(s, vue, rot, p.getUUID().equals(s.owner()));
            if (!g.dansPlan(lien.otherPos()).equals(partie.head())) continue;
            violet(g);
            Bras.ranger(vue, complement(porteur, lien, partie, s));
            return g;
        }
        return null;
    }

    /** Les blocs créatifs d'une partie mobile ; ceux de la coque suivent déjà la copie de ses blocs. */
    private static void violet(Reglages.Grille g) {
        ShipBlockStorage plan = Plans.stockage(g.plan());
        Marques garde = new Marques();
        MarquesVaisseau.de(g.ship().getStorage()).forEach((pos, v) -> {
            BlockPos ici = g.dansPlan(BlockPos.of(pos));
            if (!plan.getBlockState(ici).isAir()) garde.set(ici.asLong(), v);
        });
        MarquesVaisseau.poser(plan, garde);
    }

    private static Bras complement(Reglages.Grille porteur, DockLink lien, BlueprintPart partie, ShipEntity tete) {
        BlockState etat = porteur.ship().getStorage().getBlockState(lien.selfPos());
        var host = porteur.ship().blockEntityHost();
        if (!(etat.getBlock() instanceof JointBase b) || host == null
            || !(host.context().getBlockEntity(lien.selfPos()) instanceof JointBaseBlockEntity be)) return Bras.RIEN;
        // axe du lien contre axe d'usine : une fusion ou un rattachement peut l'avoir retourné, le sens de l'angle en dépend
        JointAxis usine = JointAxis.spawn(b.kind(), lien.selfPos(), SEBlock.facing(etat), FacingRollBlock.roll(etat));
        boolean inverse = lien.joint().axis().axis().dot(usine.axis()) < 0;
        double angle = Double.NaN;
        if (b.kind() == JointKind.ROTOR) {
            double tours = Math.rint((be.turnValue() - partie.value()) / (2.0 * Math.PI));
            if (tours != 0) angle = partie.value() + tours * 2.0 * Math.PI;
        }
        return new Bras(tete.getCustomName() == null ? "" : tete.getCustomName().getString(), inverse, angle);
    }
}
