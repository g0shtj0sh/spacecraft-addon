package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.ship.ConnectorBlock;
import com.spacecraft.content.block.ship.MergeBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.ship.ConnectorBlockEntity;
import com.spacecraft.content.blockentity.ship.MergeBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.assembly.MergeService;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.dock.DockingService;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Connecteurs, plaques magnétiques et blocs de fusion : verrouillé, prêt, ou pourquoi pas. */
final class AssemLiens {
	/** Au-delà, les deux blocs ne sont pas en train de se chercher. */
	private static final double PROCHE = 1.5;

	/** Le bloc d'en face : sa grille (null = le monde), sa case, l'écart entre les faces et l'angle. */
	private record Face(@Nullable ShipEntity ship, BlockPos pos, BlockState etat, double ecart, double angle) {}

	private AssemLiens() {}

	static void verifier(Vue vue, Rapport rapport, SEBlockEntity be) {
		if (vue.muet(be) == Vue.Muet.INACHEVE || vue.muet(be) == Vue.Muet.ABIME) return;
		if (be instanceof ConnectorBlockEntity c) connecteur(vue, rapport, c);
		else if (be instanceof MergeBlockEntity m) fusion(vue, rapport, m);
	}

	private static boolean lie(Vue vue, BlockPos pos, DockLink.Kind sorte) { return vue.vaisseau != null && vue.vaisseau.dock().linkAt(sorte, pos) != null; }

	private static void connecteur(Vue vue, Rapport rapport, ConnectorBlockEntity c) {
		BlockPos pos = c.gridPos();
		String sujet = "liens";
		if (lie(vue, pos, DockLink.Kind.CONNECTOR) || vue.vaisseau == null && c.worldLink() != null) {
			var etat = c.statusDetail();
			if (etat.bad()) rapport.ajouter(vue, AssemFiche.fiche("assem.transfert", sujet, Gravite.NOTE, pos, Component.translatable(etat.key())).forme(Forme.boite(Forme.ORANGE, pos)));
			return;
		}
		if (DockingService.get(vue.niveau).isReady(vue.vaisseau, pos)) { pret(vue, rapport, pos); return; }
		Face f = enFace(vue, c, ConnectorBlock.class);
		if (f == null) return;
		Object enFace = f.ship == null ? vue.niveau.getBlockEntity(f.pos) : f.ship.blockEntityHost() == null ? null : f.ship.blockEntityHost().get(f.pos);
		if (!(enFace instanceof ConnectorBlockEntity autre)) return;
		if (!autre.isFunctional()) {
			rapport.ajouter(vue, AssemFiche.fiche("assem.connecteur_abime", sujet, Gravite.ATTENTION, pos).forme(Forme.boite(Forme.ORANGE, pos)));
			return;
		}
		double vitesse = vitesse(vue.vaisseau, f.ship);
		if (f.ecart <= ShipSettings.connectorCaptureDistance && f.angle <= ShipSettings.connectorCaptureAngleDeg && vitesse <= ShipSettings.dockMaxRelativeSpeed) return;
		rapport.ajouter(vue, mesures("assem.connecteur", sujet, pos, f, vitesse, ShipSettings.connectorCaptureDistance));
	}

	private static Panne mesures(String code, String sujet, BlockPos pos, Face f, double vitesse, double limite) {
		return AssemFiche.fiche(code, sujet, Gravite.ATTENTION, pos, Textes.nombre(f.ecart), Math.round(f.angle), Textes.nombre(vitesse))
			.texte(t(code + ".cause", Textes.nombre(f.ecart), Math.round(f.angle), Textes.nombre(vitesse)), t(code + ".geste", Textes.nombre(limite)))
			.forme(Forme.boite(Forme.ORANGE, pos)).poids(6);
	}

	private static void pret(Vue vue, Rapport rapport, BlockPos pos) {
		Panne p = AssemFiche.repare(AssemFiche.fiche("assem.connecteur_pret", "liens", Gravite.NOTE, pos).forme(Forme.boite(Forme.VERT, pos)), "assem.connecteur_pret");
		rapport.ajouter(vue, p.remede(Remede.libre(t("bouton.verrouiller"), t("assem.connecteur_pret.question"), t("assem.connecteur_pret.suite"), List.of(), (joueur, v) -> {
			Component non = droit(joueur, v, pos);
			if (non != null) return Remede.Resultat.refus(non);
			DockingService.get(joueur.level()).requestLock(v.ctx, pos, joueur);
			return Remede.Resultat.fait(j -> {
				Component refus = droit(j, v, pos);
				if (refus != null) return refus;
				DockingService.get(j.level()).requestUnlock(v.ctx, pos, j, lie(v, pos, DockLink.Kind.CONNECTOR));
				return null;
			});
		})));
	}

	private static @Nullable Component droit(net.minecraft.server.level.ServerPlayer joueur, Vue vue, BlockPos pos) {
		return vue.ctx.getBlockEntity(pos) instanceof SEBlockEntity be ? Droits.bloc(joueur, be) : t("refus.disparu");
	}

	private static void fusion(Vue vue, Rapport rapport, MergeBlockEntity m) {
		BlockPos pos = m.gridPos();
		String sujet = "liens";
		Face f = enFace(vue, m, MergeBlock.class);
		if (f == null) return;
		if (vue.vaisseau == null || f.ship == null) {
			rapport.ajouter(vue, AssemFiche.fiche("assem.fusion_sol", sujet, Gravite.ATTENTION, pos).forme(Forme.boite(Forme.ORANGE, pos)));
			return;
		}
		if (vue.muet(m) == Vue.Muet.ETEINT) {
			Panne p = AssemFiche.repare(AssemFiche.fiche("assem.fusion_eteint", sujet, Gravite.ATTENTION, pos).forme(Forme.boite(Forme.ORANGE, pos)), "assem.fusion_eteint");
			rapport.ajouter(vue, p.remede(Remede.allumer(t("assem.fusion_eteint.question"), t("assem.fusion_eteint.suite"), List.of(m))));
			return;
		}
		double vitesse = vitesse(vue.vaisseau, f.ship), tour = f.ship.getAngularVelocity().distance(vue.vaisseau.getAngularVelocity());
		if (f.ecart <= ShipSettings.mergeCaptureDistance && f.angle <= ShipSettings.mergeCaptureAngleDeg && vitesse <= MergeService.MAX_RELATIVE_SPEED && tour <= MergeService.MAX_RELATIVE_ANGULAR) return;
		rapport.ajouter(vue, mesures("assem.fusion", sujet, pos, f, vitesse, ShipSettings.mergeCaptureDistance));
	}

	private static double vitesse(@Nullable ShipEntity a, @Nullable ShipEntity b) {
		var va = a == null ? new org.joml.Vector3d() : new org.joml.Vector3d(a.getVelocity());
		return b == null ? va.length() : va.distance(b.getVelocity());
	}

	private static Vec3 monde(@Nullable ShipEntity ship, Vec3 local) { return ship == null ? local : ship.getTransform().toWorld(local); }

	/** Le bloc de même sorte le plus proche en face, sur un autre vaisseau ou dans le monde, hors de la même construction. */
	private static @Nullable Face enFace(Vue vue, SEBlockEntity moi, Class<?> sorte) {
		Direction sens = SEBlock.facing(moi.getBlockState());
		Vec3 centre = Vec3.atCenterOf(moi.gridPos()), bout = centre.add(Vec3.atLowerCornerOf(sens.getUnitVec3i()).scale(0.5));
		Vec3 face = monde(vue.vaisseau, bout), normale = face.subtract(monde(vue.vaisseau, centre)).normalize();
		Face meilleur = null;
		for (ShipEntity autre : ShipManager.get(vue.niveau).intersecting(new AABB(face, face).inflate(3))) {
			if (vue.construction.members().stream().anyMatch(x -> x.context().ship().orElse(null) == autre)) continue;
			meilleur = chercher(autre, vue, sorte, autre.getTransform().toLocal(face), face, normale, meilleur);
		}
		if (vue.vaisseau != null) meilleur = chercher(null, vue, sorte, face, face, normale, meilleur);
		return meilleur;
	}

	private static @Nullable Face chercher(@Nullable ShipEntity autre, Vue vue, Class<?> sorte, Vec3 local, Vec3 face, Vec3 normale, @Nullable Face meilleur) {
		BlockPos milieu = BlockPos.containing(local);
		for (BlockPos p : BlockPos.betweenClosed(milieu.offset(-2, -2, -2), milieu.offset(2, 2, 2))) {
			// Au bord d'une zone chargée : lire la case ferait charger le morceau de monde d'à côté.
			if (autre == null && !vue.niveau.isLoaded(p)) continue;
			BlockState etat = autre == null ? vue.niveau.getBlockState(p) : autre.getBlockState(p);
			if (!sorte.isInstance(etat.getBlock())) continue;
			Vec3 c = Vec3.atCenterOf(p), b = c.add(Vec3.atLowerCornerOf(SEBlock.facing(etat).getUnitVec3i()).scale(0.5));
			Vec3 sa = monde(autre, b), n = sa.subtract(monde(autre, c)).normalize();
			double ecart = sa.distanceTo(face), angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, -n.dot(normale)))));
			// Dos à dos ou de côté : ils ne se cherchent pas.
			if (ecart <= PROCHE && angle <= 45 && (meilleur == null || ecart < meilleur.ecart)) meilleur = new Face(autre, p.immutable(), etat, ecart, angle);
		}
		return meilleur;
	}
}
