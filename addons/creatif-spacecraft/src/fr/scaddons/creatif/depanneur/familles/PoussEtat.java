package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.ship.LargeLandingGearBlock;
import com.spacecraft.content.block.ship.LandingGearBlock;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.control.ShipControlState;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.dock.DockingService;
import com.spacecraft.ship.dock.ShipCluster;
import com.spacecraft.ship.wheel.WheelService;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Ce qui retient le vaisseau entier : ancre, garage, frein, train, amarrage, zone. */
final class PoussEtat {
	private PoussEtat() {}

	static void verifier(Vue vue, Rapport rapport, ShipEntity ship) {
		BlockPos ici = vue.visee;
		ShipControlState control = ship.control();
		ShipCluster cluster = ship.dock().cluster();
		switch (ship.getMotionState()) {
			case ANCHORED -> rapport.ajouter(vue, fiche("pouss.ancre", Gravite.ATTENTION, ici).repare(t("pouss.ancre.repare"), t("pouss.ancre.repare_texte")).remede(liberer(ship)).poids(9));
			case PARKED -> rapport.ajouter(vue, fiche("pouss.gare", Gravite.NOTE, ici).poids(2));
			case BELOW_WORLD -> rapport.ajouter(vue, fiche("pouss.sous_monde", Gravite.ATTENTION, ici));
			case FROZEN -> rapport.ajouter(vue, fiche("pouss.gele", Gravite.NOTE, ici));
			default -> {}
		}
		if (control.handbrake() && WheelService.hasWheels(ship))
			rapport.ajouter(vue, fiche("pouss.frein", Gravite.NOTE, ici).repare(t("pouss.frein.repare"), t("pouss.frein.repare_texte"))
				.remede(Remede.pilotage(t("pouss.frein.bouton"), t("pouss.frein.question"), t("pouss.frein.suite"), ship, control::handbrake, control::setHandbrake, false)));
		if (control.isCoasting(vue.niveau.getGameTime())) rapport.ajouter(vue, fiche("pouss.elan", Gravite.NOTE, ici));
		for (DockLink lien : ship.dock().links()) if (lien.kind() == DockLink.Kind.GEAR && patin(ship, lien)) {
			BlockPos train = lien.selfPos();
			Panne p = fiche("pouss.train", Gravite.NOTE, ship == vue.vaisseau ? train : ici);
			if (ship == vue.vaisseau) p.forme(Forme.boite(Forme.ORANGE, train));
			rapport.ajouter(vue, p);
			break;
		}
		if (cluster == null) return;
		if (cluster.isHeld()) rapport.ajouter(vue, fiche("pouss.retenu", Gravite.ATTENTION, ici).poids(7));
		else if (cluster.isStatic() || cluster.isWorldLinked()) rapport.ajouter(vue, fiche("pouss.tenu", Gravite.NOTE, ici));
		if (DockingService.barredFromCommand(ship)) rapport.ajouter(vue, fiche("pouss.autre_commande", Gravite.NOTE, ici));
	}

	/** Vrai du côté du patin ; du côté du pont, c'est l'autre vaisseau qui s'accroche. */
	private static boolean patin(ShipEntity ship, DockLink lien) {
		return lien.side() == DockLink.GearSide.PAD || lien.side() == DockLink.GearSide.UNKNOWN && (ship.getBlockState(lien.selfPos()).getBlock() instanceof LandingGearBlock || ship.getBlockState(lien.selfPos()).getBlock() instanceof LargeLandingGearBlock);
	}

	private static Panne fiche(String code, Gravite gravite, BlockPos cible) { return PoussFiche.fiche(code, "vaisseau", gravite, cible); }

	private static Remede liberer(ShipEntity ship) {
		return Remede.libre(t("pouss.ancre.bouton"), t("pouss.ancre.question"), t("pouss.ancre.suite"), List.of(), (joueur, vue) -> {
			Component non = Droits.operateur(joueur);
			if (non != null) return Remede.Resultat.refus(non);
			if (ship.isRemoved() || !ship.isAnchored()) return Remede.Resultat.refus(t("annuler.change"));
			ship.setAnchored(false);
			return Remede.Resultat.fait(j -> {
				Component refus = Droits.operateur(j);
				if (refus != null) return refus;
				if (ship.isRemoved() || ship.isAnchored()) return t("annuler.change");
				ship.setAnchored(true);
				return null;
			});
		});
	}
}
