package fr.scaddons.creatif.depanneur.familles;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.content.blockentity.mech.WheelSuspensionBlockEntity;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.depanneur.Controle;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.List;

/** Assemblage : construction au sol, liens, articulations, roues, puis le vaisseau assemblé. */
public final class Assem implements Controle {
	@Override public Famille famille() { return Famille.ASSEM; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		ShipEntity ship = vue.vaisseau;
		if (ship != null && ship.isUnreadable()) return List.of();
		AssemMeca meca = new AssemMeca();
		List<Etape> etapes = new ArrayList<>();
		etapes.add(Etape.pourChaque(() -> vue.machines, (SEBlockEntity be) -> {
			if (be instanceof JointBaseBlockEntity base) meca.articulation(vue, base);
			else if (be instanceof WheelSuspensionBlockEntity roue) { if (ship != null) meca.roue(vue, roue); }
			else AssemLiens.verifier(vue, rapport, be);
		}));
		etapes.add(Etape.une(() -> meca.articulations(vue, rapport)));
		if (ship == null) {
			if (vue.principale) etapes.addAll(AssemBase.etapes(vue, rapport));
			// « Décollage » : la poussée d'une base se compare à son poids, connu seulement maintenant.
			if (vue.principale && vue.decollage) etapes.add(Etape.ensuite(() -> Pouss.auSol(vue, rapport)));
			return etapes;
		}
		etapes.add(Etape.une(() -> {
			meca.roues(vue, rapport, ship);
			if (vue.principale) AssemMeca.limite(vue, rapport, ship);
		}));
		if (vue.principale) etapes.addAll(AssemVol.etapes(vue, rapport, ship));
		return etapes;
	}
}
