package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.content.blockentity.mech.WheelSuspensionBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.joint.JointDrive;
import com.spacecraft.ship.joint.JointHeads;
import com.spacecraft.ship.joint.JointSettings;
import com.spacecraft.ship.wheel.WheelParams;
import com.spacecraft.ship.wheel.WheelSet;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Articulations et roues : une fiche par cause. */
final class AssemMeca {
	private final List<WheelSuspensionBlockEntity> eteintes = new ArrayList<>(), freinees = new ArrayList<>(), nulles = new ArrayList<>(), courant = new ArrayList<>(),
		genees = new ArrayList<>(), enLAir = new ArrayList<>(), roues = new ArrayList<>();

	/** Les articulations en difficulté, rangées par code : une fiche par cause. */
	private final Map<String, List<JointBaseBlockEntity>> bras = new LinkedHashMap<>();
	private final List<JointBaseBlockEntity> verrousGenants = new ArrayList<>();

	void articulation(Vue vue, JointBaseBlockEntity base) {
		Vue.Muet muet = vue.muet(base);
		if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return;
		String code = muet == Vue.Muet.ETEINT ? "assem.joint_eteint" : diagnostic(base);
		if (code != null) bras.computeIfAbsent(code, c -> new ArrayList<>()).add(base);
	}

	private @Nullable String diagnostic(JointBaseBlockEntity base) {
		if (!base.hasHead()) {
			if (!base.autoHead()) return "assem.sans_tete";
			return switch (base.status()) {
				case HEAD_MISSING -> "assem.tete_composant";
				case HEAD_OBSTRUCTED -> "assem.tete_place";
				case LIMIT -> "assem.tete_limite";
				case HEAD_LOOPED -> "assem.tete_boucle";
				case SHIP_LIMIT -> "assem.tete_vaisseaux";
				default -> "assem.tete_attente";
			};
		}
		if (base.isLocked()) {
			if (base.mode() == JointDrive.Mode.VELOCITY ? base.velocity() != 0 : Math.abs(base.target() - base.value()) > 0.01) verrousGenants.add(base);
			return "assem.joint_verrou";
		}
		return switch (base.status()) {
			case CONFLICT -> "assem.boucle";
			case HELD -> "assem.retenue";
			case UNPOWERED -> "assem.joint_courant";
			case BLOCKED -> "assem.joint_bloque";
			case OVERLOADED -> "assem.joint_surcharge";
			case AT_LIMIT -> "assem.joint_butee";
			default -> null;
		};
	}

	void articulations(Vue vue, Rapport rapport) {
		bras.forEach((code, bases) -> {
			Gravite gravite = switch (code) {
				case "assem.joint_courant" -> Gravite.PANNE;
				case "assem.joint_butee" -> Gravite.NOTE;
				// Verrouillée sans ordre de mouvement : sûrement voulu.
				case "assem.joint_verrou" -> verrousGenants.isEmpty() ? Gravite.NOTE : Gravite.ATTENTION;
				default -> Gravite.ATTENTION;
			};
			List<JointBaseBlockEntity> visees = code.equals("assem.joint_verrou") && !verrousGenants.isEmpty() ? verrousGenants : bases;
			Panne p = AssemFiche.boites(code, gravite, visees.stream().map(JointBaseBlockEntity::gridPos).toList(), Textes.nom(visees.getFirst()));
			switch (code) {
				case "assem.joint_eteint" -> AssemFiche.repare(p, code).remede(Remede.allumer(t("assem.joint_eteint.question"), t("assem.joint_eteint.suite"), visees));
				case "assem.sans_tete" -> AssemFiche.repare(p, code).remede(Remede.reglages(t("bouton.regler"), t("assem.sans_tete.question"), t("assem.sans_tete.suite"),
					visees.stream().map(b -> new Remede.Reglage<Boolean>(b, b::autoHead, b::setAutoHead, true)).toList()));
				case "assem.joint_verrou" -> AssemFiche.repare(p, code).remede(Remede.reglages(t("bouton.deverrouiller"), t("assem.joint_verrou.question"), t("assem.joint_verrou.suite"),
					visees.stream().map(b -> new Remede.Reglage<Boolean>(b, b::isLocked, b::setLocked, false)).toList()));
				case "assem.tete_attente", "assem.joint_courant" -> p.cacheePar("elec.sans_courant");
				default -> {}
			}
			rapport.ajouter(vue, p);
		});
	}

	/** Limite d'articulations du groupe. */
	static void limite(Vue vue, Rapport rapport, ShipEntity ship) {
		int n = JointHeads.jointsInGroup(vue.niveau, ship, null);
		if (n >= JointSettings.maxJointsPerCluster) rapport.ajouter(vue, AssemFiche.fiche("assem.trop_articulations", "vaisseau", Gravite.NOTE, vue.visee, n));
	}

	void roue(Vue vue, WheelSuspensionBlockEntity r) {
		Vue.Muet muet = vue.muet(r);
		if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return;
		if (muet == Vue.Muet.ETEINT) { eteintes.add(r); return; }
		roues.add(r);
		WheelParams p = r.params();
		if (p.brake()) freinees.add(r);
		if (p.propulsion() && (p.powerPct() == 0 || p.maxSpeed() == 0)) nulles.add(r);
		switch (r.state()) {
			case NO_POWER -> courant.add(r);
			case OBSTRUCTED -> genees.add(r);
			case AIRBORNE -> enLAir.add(r);
			default -> {}
		}
	}

	void roues(Vue vue, Rapport rapport, ShipEntity ship) {
		if (!eteintes.isEmpty()) rapport.ajouter(vue, AssemFiche.repare(roue("assem.roue_eteinte", Gravite.ATTENTION, eteintes), "assem.roue_eteinte")
			.remede(Remede.allumer(t("assem.roue_eteinte.question"), t("assem.roue_eteinte.suite"), eteintes)));
		if (!freinees.isEmpty()) rapport.ajouter(vue, AssemFiche.repare(roue("assem.roue_frein", Gravite.ATTENTION, freinees), "assem.roue_frein")
			.remede(Remede.reglages(t("bouton.regler"), t("assem.roue_frein.question"), t("assem.roue_frein.suite"), freinees.stream()
				.map(r -> new Remede.Reglage<WheelParams>(r, r::params, r::setParams, r.params().withBrake(false))).toList())));
		if (!nulles.isEmpty()) rapport.ajouter(vue, AssemFiche.repare(roue("assem.roue_puissance", Gravite.ATTENTION, nulles), "assem.roue_puissance")
			.remede(Remede.reglages(t("bouton.regler"), t("assem.roue_puissance.question"), t("assem.roue_puissance.suite"), nulles.stream().map(r -> {
				WheelParams base = WheelParams.defaults(r.size());
				return new Remede.Reglage<WheelParams>(r, r::params, r::setParams, r.params().withPowerPct(base.powerPct(), r.size()).withMaxSpeed(base.maxSpeed(), r.size()));
			}).toList())));
		// Un véhicule garé ou endormi garde un état périmé.
		boolean eveille = ship.getMotionState() == ShipEntity.MotionState.ACTIVE;
		if (eveille && !courant.isEmpty()) rapport.ajouter(vue, roue("assem.roue_courant", Gravite.PANNE, courant).cacheePar("elec.sans_courant"));
		if (!genees.isEmpty()) rapport.ajouter(vue, roue("assem.roue_gene", Gravite.NOTE, genees));
		if (eveille && !roues.isEmpty() && enLAir.size() == roues.size()) rapport.ajouter(vue, roue("assem.roue_air", Gravite.NOTE, enLAir));
		int total = roues.size() + eteintes.size();
		if (total > WheelSet.MAX_WHEELS) rapport.ajouter(vue, AssemFiche.fiche("assem.trop_roues", "vaisseau", Gravite.ATTENTION, vue.visee, total - WheelSet.MAX_WHEELS));
	}

	private static Panne roue(String code, Gravite gravite, List<WheelSuspensionBlockEntity> liste) {
		return AssemFiche.boites(code, gravite, liste.stream().map(WheelSuspensionBlockEntity::gridPos).toList(), liste.size());
	}
}
