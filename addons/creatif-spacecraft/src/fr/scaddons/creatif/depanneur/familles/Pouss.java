package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import com.spacecraft.grid.gas.GasPool;
import com.spacecraft.grid.gas.GasType;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.control.ShipController;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.dock.ShipCluster;
import fr.scaddons.creatif.depanneur.Controle;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Propulsion : chaque propulseur, puis le vaisseau entier. */
public final class Pouss implements Controle {
	@Override public Famille famille() { return Famille.POUSS; }

	private static final class Releve {
		final List<ThrusterBlockEntity> tous = new ArrayList<>(), eteints = new ArrayList<>(), brides = new ArrayList<>(), courant = new ArrayList<>(),
			sansTube = new ArrayList<>(), secs = new ArrayList<>();
		final Map<ConveyorNetwork, GasPool> gaz = new IdentityHashMap<>();
	}

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		ShipEntity ship = vue.vaisseau;
		if (ship == null) return List.of();
		if (ship.isUnreadable()) {
			if (vue.principale) rapport.impossible(Famille.POUSS, t("pouss.illisible"));
			return List.of();
		}
		boolean piece = ship.dock().links().stream().anyMatch(l -> l.kind() == DockLink.Kind.JOINT && l.joint() != null && !l.joint().base());
		// Un autre vaisseau simplement amarré : ses réglages ne concernent que lui.
		if (!vue.principale && !piece) return List.of();
		if (piece && !vue.principale) return List.of(Etape.une(() -> pieceMobile(vue, rapport)));
		Releve r = new Releve();
		PoussFlamme flamme = new PoussFlamme(vue);
		ShipCluster cluster = ship.dock().cluster();
		ShipEntity commande = cluster != null && cluster.isDynamic() && cluster.controlMember() != null ? cluster.controlMember() : ship;
		boolean passif = commande != ship && !piece;
		double courant = ShipController.powerFactor(vue.ctx.grid().power().lastReport());
		List<Etape> etapes = new ArrayList<>();
		etapes.add(Etape.pourChaque(() -> vue.machines(ThrusterBlockEntity.class), p -> { trier(vue, r, courant, p); flamme.suivre(p); }));
		etapes.add(Etape.une(() -> {
			if (piece) pieceMobile(vue, rapport);
			else propulseurs(vue, rapport, r, passif);
			flamme.conclure(rapport);
		}));
		if (passif) etapes.add(Etape.une(() -> rapport.ajouter(vue, PoussFiche.fiche("pouss.autre_commande", "vaisseau", Gravite.NOTE, vue.visee))));
		else {
			etapes.add(Etape.une(() -> PoussEtat.verifier(vue, rapport, commande)));
			// Sans poste ni commande à distance, rien ne se pilote : la famille Commandes le dit.
			if (commande.seats().hasControls()) etapes.addAll(PoussVol.etapes(vue, rapport, commande));
		}
		return etapes;
	}

	/** Une base, comme si elle était assemblée. */
	static List<Etape> auSol(Vue vue, Rapport rapport) {
		if (vue.corps == null || vue.partielle) return List.of();
		Releve r = new Releve();
		PoussFlamme flamme = new PoussFlamme(vue);
		double courant = ShipController.powerFactor(vue.ctx.grid().power().lastReport());
		List<Etape> etapes = new ArrayList<>();
		etapes.add(Etape.pourChaque(() -> vue.machines(ThrusterBlockEntity.class), p -> { trier(vue, r, courant, p); flamme.suivre(p); }));
		etapes.add(Etape.une(() -> { propulseurs(vue, rapport, r, false); flamme.conclure(rapport); }));
		etapes.addAll(PoussVol.etapes(vue, rapport, null));
		return etapes;
	}

	/** L'hydrogène que ce propulseur peut atteindre ; null sans tube. Même recherche que le jeu en vol. */
	static @Nullable GasPool cuves(Vue vue, ThrusterBlockEntity p, Map<ConveyorNetwork, GasPool> lues) {
		ConveyorNetwork reseau = vue.ctx.grid().conveyorNetwork(p.gridPos());
		return reseau == null ? null : lues.computeIfAbsent(reseau, n -> vue.vaisseau != null ? n.gasFor(vue.niveau, vue.vaisseau.owner(), vue.vaisseau.ownerName()) : n.gasFor(p));
	}

	private static void trier(Vue vue, Releve r, double courant, ThrusterBlockEntity p) {
		r.tous.add(p);
		Vue.Muet muet = vue.muet(p);
		if (muet == Vue.Muet.ETEINT) r.eteints.add(p);
		if (muet != Vue.Muet.NON) return;
		if (p.powerLimitPct() <= 0) r.brides.add(p);
		if (!p.thrusterType().usesHydrogen()) {
			if (courant <= 0) r.courant.add(p);
			return;
		}
		GasPool cuves = cuves(vue, p, r.gaz);
		if (cuves == null) r.sansTube.add(p);
		else if (cuves.available(GasType.HYDROGEN) <= 1.0e-6) r.secs.add(p);
	}

	private static void pieceMobile(Vue vue, Rapport rapport) {
		List<ThrusterBlockEntity> l = vue.machines(ThrusterBlockEntity.class);
		if (!l.isEmpty()) rapport.ajouter(vue, PoussFiche.blocs("pouss.piece_mobile", Gravite.NOTE, l, l.size()));
	}

	private static void propulseurs(Vue vue, Rapport rapport, Releve r, boolean amarre) {
		if (!r.eteints.isEmpty()) {
			// Tout éteint (vaisseau coupé), ou chaque sens garde un propulseur en marche (croisière sur une seule famille) : voulu.
			java.util.Set<net.minecraft.core.Direction> marche = java.util.EnumSet.noneOf(net.minecraft.core.Direction.class);
			for (ThrusterBlockEntity p : r.tous) if (p.isWorking() && p.powerLimitPct() > 0) marche.add(p.nozzle());
			Gravite g = amarre || r.eteints.size() == r.tous.size() || r.eteints.stream().allMatch(p -> marche.contains(p.nozzle())) ? Gravite.NOTE : Gravite.ATTENTION;
			Panne p = PoussFiche.blocs("pouss.eteint", g, r.eteints, r.eteints.size()).poids(8)
				.repare(t("pouss.eteint.repare"), t("pouss.eteint.repare_texte"))
				.remede(Remede.allumer(t("pouss.eteint.question"), t("pouss.eteint.suite"), r.eteints));
			// Tout éteint : « trop lourd » n'en est que la suite, le vaisseau est rangé.
			rapport.ajouter(vue, r.eteints.size() == r.tous.size() ? p.tranquille() : p);
		}
		if (!r.brides.isEmpty()) {
			Panne p = PoussFiche.blocs("pouss.bride", Gravite.ATTENTION, r.brides, r.brides.size()).poids(8)
				.repare(t("pouss.bride.repare"), t("pouss.bride.repare_texte"));
			rapport.ajouter(vue, p.remede(Remede.reglages(t("bouton.regler"), t("pouss.bride.question"), t("pouss.bride.suite"), r.brides.stream()
				.map(b -> new Remede.Reglage<Integer>(b, b::powerLimitPct, b::setPowerLimitPct, ThrusterBlockEntity.FULL_POWER_PCT)).toList())));
		}
		if (!r.courant.isEmpty()) rapport.ajouter(vue, PoussFiche.blocs("pouss.sans_courant", Gravite.PANNE, r.courant, r.courant.size()).cacheePar("elec.sans_courant"));
		if (!r.sansTube.isEmpty()) rapport.ajouter(vue, PoussFiche.blocs("pouss.hydrogene_relie", Gravite.PANNE, r.sansTube, r.sansTube.size()).poids(8).cacheePar("h2.coupe", "h2.sans_reservoir", "h2.cuve_eteinte", "h2.autrui"));
		if (!r.secs.isEmpty()) rapport.ajouter(vue, PoussFiche.blocs("pouss.hydrogene_vide", Gravite.ATTENTION, r.secs, r.secs.size())
			.cacheePar("h2.vide", "h2.coupe", "h2.sans_reservoir", "h2.cuve_eteinte", "h2.autrui", "h2.remplit", "h2.cuve_isolee"));
	}
}
