package fr.scaddons.robotprinter;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Ce que le joueur voit avant de confirmer. Rien n'est pris ni touché ici. « marque » : le résultat en un nombre ; au lancement tout est réexaminé, et
 * si la marque a changé la station redemande.
 */
record Examen(UUID vaisseau, String nom, boolean recycle, Source source, String refNom, @Nullable Reference reference, @Nullable Releve releve, Lot lot, int blocs, int marque,
              @Nullable Component refus) {
    /** Comment la station sait à quoi le vaisseau doit ressembler. */
    enum Source { IDENTIFIANT, FORME, PLAN, AUCUNE }

    private static Component texte(String cle, Object... args) {
        return Component.translatable("gui.sc_robot_printer.refus." + cle, args);
    }

    static String nom(ShipEntity ship) {
        return ship.getCustomName() == null ? "" : ship.getCustomName().getString();
    }

    private static Examen rien(ShipEntity ship, boolean recycle, Component refus) {
        return new Examen(ship.getUUID(), nom(ship), recycle, Source.AUCUNE, "", null, null, new Lot(), ship.getStorage().blockCount(), 0, refus);
    }

    /** choisi : le plan montré par la station, si le joueur veut s'en servir ; null = la station cherche elle-même. */
    static Examen reparer(ShipEntity ship, Player joueur, @Nullable BlueprintData choisi, byte @Nullable [] octets) {
        GridContext bord = ship.gridContext();
        if (bord == null) return rien(ship, false, texte("vaisseau_absent"));
        Reference r = null;
        Source source = Source.IDENTIFIANT;
        if (choisi != null && octets != null) {
            Forme.Trouve t = Forme.chercher(ship, List.of(choisi), Regles.RESSEMBLE_CHOISI);
            if (t == null) return rien(ship, false, texte("plan_different", choisi.name()));
            if (t.ambigu()) return rien(ship, false, texte("ambigu"));
            source = Source.PLAN;
            r = new Reference(ship.getUUID(), joueur.getUUID(), choisi.name(), System.currentTimeMillis(), 0, net.minecraft.core.BlockPos.ZERO, octets).pour(ship.getUUID(), joueur.getUUID(), t.pose().transform());
        } else {
            r = Memoire.de(ship);
            if (r != null && r.plan() == null) r = null;
            if (r == null) {
                List<Reference> siens = new ArrayList<>(Memoire.deJoueur(joueur.getUUID()));
                siens.removeIf(x -> x.plan() == null);
                Forme.Trouve t = Forme.chercher(ship, siens.stream().map(x -> Objects.requireNonNull(x.plan())).toList(), Regles.RESSEMBLE);
                if (t == null) return rien(ship, false, texte("inconnu"));
                if (t.ambigu()) return rien(ship, false, texte("ambigu"));
                source = Source.FORME;
                r = siens.get(t.rang()).pour(ship.getUUID(), joueur.getUUID(), t.pose().transform());
            }
        }
        Releve l = Releve.de(ship, bord, Chantier.abord(r.plan(), r.transform()));
        return new Examen(ship.getUUID(), nom(ship), false, source, r.nom, r, l, l.besoin(), l.aFaire(), l.marque(), null);
    }

    static Examen recycler(ShipEntity ship) {
        GridContext bord = ship.gridContext();
        if (bord == null) return rien(ship, true, texte("vaisseau_absent"));
        Component avant = Demontage.aViderAvant(ship, bord);
        if (avant != null) return rien(ship, true, texte("vider_avant", avant));
        Lot l = Demontage.aBord(ship, bord);
        int blocs = ship.getStorage().blockCount();
        // le contenu d'une machine qui tourne change sans cesse : seuls les blocs font la marque
        return new Examen(ship.getUUID(), nom(ship), true, Source.AUCUNE, "", null, null, l, blocs, blocs + 1, null);
    }
}
