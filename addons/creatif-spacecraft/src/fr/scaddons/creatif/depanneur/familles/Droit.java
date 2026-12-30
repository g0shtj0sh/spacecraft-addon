package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.access.AccessRules;
import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.life.GasTankBlockEntity;
import com.spacecraft.content.blockentity.ship.CameraBlockEntity;
import com.spacecraft.content.blockentity.ship.ConnectorBlockEntity;
import com.spacecraft.content.blockentity.ship.RemoteControlBlockEntity;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.ship.ShipChunkTicket;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.limit.ShipLimits;
import com.spacecraft.space.orbit.OrbitState;
import com.spacecraft.space.orbit.OrbitTransitions;
import fr.scaddons.creatif.depanneur.Controle;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** À qui sont le vaisseau et ses blocs, zones protégées, limites du serveur. Jamais le nom ni la position de ce qui est à un autre. */
public final class Droit implements Controle {
	@Override public Famille famille() { return Famille.DROIT; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		ShipEntity vaisseau = vue.vaisseau;
		boolean protege = ShipOwnership.protectionActive(vue.niveau.getServer());
		List<BlockPos> autrui = new ArrayList<>(), zone = new ArrayList<>(), prives = new ArrayList<>();
		UUID reference = vaisseau != null ? vaisseau.owner() : vue.joueur.getUUID();
		String nom = vaisseau != null ? vaisseau.ownerName() : vue.joueur.getScoreboardName();
		/* Coin le plus petit et le plus grand des cases, pour la taille en orbite. */
		int[] boite = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		List<Etape> etapes = new ArrayList<>();
		if (protege) etapes.add(Etape.pourChaque(() -> vue.machines, (SEBlockEntity be) -> {
			/* À bord, tout se règle avec les droits du vaisseau : seuls les réserves et les connecteurs gardent leur poseur. */
			boolean compte = vaisseau == null || be instanceof GasTankBlockEntity || be instanceof BatteryBlockEntity || be instanceof ConnectorBlockEntity;
			if (compte && reference != null && !AccessRules.ownersAllied(vue.niveau, reference, nom, be.placer(), be.placerName())) autrui.add(be.gridPos());
			else if (vaisseau == null && !LogicPermissions.mayConfigure(vue.joueur, vue.ctx, be.gridPos()) && AccessRules.mayAccess(vue.joueur, be.placer(), be.placerName())) zone.add(be.gridPos());
		}));
		if (vaisseau != null && vue.principale) etapes.add(Etape.pourChaque(vue::cases, (Long c) -> {
			for (int i = 0; i < 3; i++) {
				int v = i == 0 ? BlockPos.getX(c) : i == 1 ? BlockPos.getY(c) : BlockPos.getZ(c);
				boite[i] = Math.min(boite[i], v); boite[i + 3] = Math.max(boite[i + 3], v);
			}
		}));
		etapes.add(Etape.une(() -> {
			if (!autrui.isEmpty()) {
				String cle = vaisseau == null ? "droit.blocs_base" : "droit.blocs_bord";
				rapport.ajouter(vue, fiche("droit.blocs_autrui", cle, Gravite.NOTE, autrui, autrui.size()).cacheePar("h2.autrui", "air.autrui"));
			}
			if (!zone.isEmpty()) rapport.ajouter(vue, fiche("droit.zone", "droit.zone", Gravite.ATTENTION, zone, zone.size()));
			if (!vue.principale) return;
			if (vaisseau != null) { if (protege) proprietaire(vue, rapport, vaisseau); taille(vue, rapport, vaisseau, boite); }
			limite(vue, rapport);
		}));
		return etapes;
	}

	private static Panne fiche(String code, String cle, Gravite gravite, List<BlockPos> cases, Object... args) {
		return Panne.de(Famille.DROIT, code, "lot", gravite, cases.getFirst())
			.noms(t(cle + ".titre", args), t(cle + ".court", args), t(cle + ".etiquette", args))
			.texte(t(cle + ".cause", args), t(cle + ".geste", args)).detail(t(cle + ".detail", args))
			.forme(Forme.boites(Forme.ORANGE, cases));
	}

	private static void proprietaire(Vue vue, Rapport rapport, ShipEntity vaisseau) {
		List<BlockPos> ici = List.of(vue.visee);
		if (vaisseau.owner() == null) {
			/* Sans propriétaire, le jeu refuse la commande à distance et les caméras. */
			boolean bloque = vue.machines.stream().anyMatch(m -> m instanceof RemoteControlBlockEntity || m instanceof CameraBlockEntity);
			Panne p = fiche("droit.sans_proprio", "droit.sans_proprio", bloque ? Gravite.ATTENTION : Gravite.NOTE, ici);
			if (Droits.operateur(vue.joueur) == null) p.repare(t("droit.sans_proprio.repare"), t("droit.sans_proprio.repare_texte")).remede(attribuer(vaisseau));
			rapport.ajouter(vue, p);
		} else if (!ShipOwnership.isCrew(vue.joueur, vaisseau)) rapport.ajouter(vue, fiche("droit.autrui", "droit.autrui", Gravite.NOTE, ici));
	}

	private static Remede attribuer(ShipEntity vaisseau) {
		return Remede.libre(t("droit.sans_proprio.bouton"), t("droit.sans_proprio.question"), t("droit.sans_proprio.suite"), List.of(), (joueur, v) -> {
			Component non = Droits.operateur(joueur);
			if (non != null) return Remede.Resultat.refus(non);
			if (vaisseau.isRemoved() || vaisseau.owner() != null) return Remede.Resultat.refus(t("refus.perime"));
			vaisseau.setOwner(joueur.getUUID(), joueur.getScoreboardName());
			return Remede.Resultat.fait(j -> {
				Component refus = Droits.operateur(j);
				if (refus != null) return refus;
				if (!Objects.equals(vaisseau.owner(), joueur.getUUID())) return t("annuler.change");
				vaisseau.setOwner(null, null);
				return null;
			});
		});
	}

	/** Trop grand pour que le serveur le charge à l'arrivée : il ne passera jamais dans l'espace (calculé comme le jeu). */
	private static void taille(Vue vue, Rapport rapport, ShipEntity vaisseau, int[] b) {
		if (b[0] > b[3]) return;
		double rayon = vaisseau.getBoundingRadius();
		boolean refuse = OrbitTransitions.state(vaisseau) == OrbitState.TOO_LARGE;
		if (!refuse && ShipChunkTicket.requiredRadius(rayon, 0) <= Math.max(ShipChunkTicket.MIN_LOAD_RADIUS, ShipSettings.maxTicketRadius)) return;
		rapport.ajouter(vue, fiche("droit.orbite", "droit.orbite", refuse ? Gravite.ATTENTION : Gravite.NOTE, List.of(vue.visee), Textes.nombre(rayon)));
	}

	private static void limite(Vue vue, Rapport rapport) {
		ShipLimits.Limit limite = ShipLimits.limitOf(vue.joueur);
		if (limite.unlimited() || ShipLimits.exempt(vue.joueur)) return;
		int compte = ShipLimits.count(vue.niveau.getServer(), vue.joueur.getUUID()).total();
		if (compte >= limite.value()) rapport.ajouter(vue, fiche("droit.limite", "droit.limite", Gravite.NOTE, List.of(vue.visee), compte, limite.value()));
	}
}
