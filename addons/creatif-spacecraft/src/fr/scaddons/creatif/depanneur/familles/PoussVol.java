package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.ship.ThrusterType;
import com.spacecraft.content.block.ship.ThrusterTypeBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.ship.GyroscopeBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.core.definition.BlockDefinitions;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.control.ShipControlState;
import com.spacecraft.ship.control.ShipController;
import com.spacecraft.ship.grid.ShipBlockEntityHost;
import com.spacecraft.ship.physics.AtmosphereModel;
import com.spacecraft.ship.physics.GravityField;
import com.spacecraft.ship.wheel.WheelService;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;
import org.joml.Matrix3d;
import org.jspecify.annotations.Nullable;
import com.spacecraft.content.blockentity.mech.WheelSuspensionBlockEntity;

/** Le vaisseau qui vole : sens sans poussée, poids, freinage, amortisseurs, gyroscopes. Calculé dans le repère du pilote. */
final class PoussVol {
	private static final String[] SENS = {"avant", "arriere", "gauche", "droite", "haut", "bas"};
	private static final double MASSE_MIN_FREIN = 1.0, ROTATION_MOLLE = 0.2, AIR_FAIBLE = 0.25;

	private final Vue vue;
	private final Rapport rapport;
	/** null : une base, lue comme si elle volait (« Décollage »). */
	private final @Nullable ShipEntity ship;
	private final double masse;
	private final double air, gravite;
	/** Par direction de poussée (repère du vaisseau) : propulseurs posés, poussée réelle, poussée tout allumé et à fond, poussée une fois les blocs finis. */
	private final int[] poses = new int[6], sansAir = new int[6];
	private final double[] reelle = new double[6], pleine = new double[6], finie = new double[6];
	private final List<ThrusterBlockEntity> manquentAir = new ArrayList<>();
	private int total;
	/** Au moins un propulseur en marche. */
	private boolean pousse;

	private PoussVol(Vue vue, Rapport rapport, @Nullable ShipEntity ship) {
		this.vue = vue; this.rapport = rapport; this.ship = ship;
		double y = ship == null ? vue.corps.hauteur() : ship.getY();
		masse = ship == null ? vue.corps.masse() : ship.physicsMass();
		air = AtmosphereModel.density(vue.niveau, y);
		gravite = GravityField.magnitude(vue.niveau, y);
	}

	static List<Etape> etapes(Vue vue, Rapport rapport, @Nullable ShipEntity ship) {
		PoussVol vol = new PoussVol(vue, rapport, ship);
		return List.of(Etape.pourChaque(() -> vol.propulseurs(), vol::compter), Etape.une(vol::conclure));
	}

	private Iterable<ThrusterBlockEntity> propulseurs() {
		if (ship == vue.vaisseau) return vue.machines(ThrusterBlockEntity.class);
		ShipBlockEntityHost host = ship.blockEntityHost();
		List<ThrusterBlockEntity> liste = new ArrayList<>();
		if (host != null) for (SEBlockEntity be : host.blockEntities()) if (be instanceof ThrusterBlockEntity p && !p.isRemoved()) liste.add(p);
		return liste;
	}

	private void compter(ThrusterBlockEntity p) {
		int d = p.nozzle().getOpposite().ordinal();
		double force = p.definition().maxThrustN() * p.thrusterType().efficiency(air);
		total++;
		poses[d]++;
		finie[d] += force;
		if (p.thrusterType() == ThrusterType.ATMOSPHERIC && air < AIR_FAIBLE) { sansAir[d]++; manquentAir.add(p); }
		if (!p.isFunctional()) return;
		pleine[d] += force;
		if (!p.isWorking()) return;
		pousse = true;
		reelle[d] += force * p.powerLimit();
	}

	private void conclure() {
		ShipControlState control = ship == null ? null : ship.control();
		boolean roues = ship == null ? !vue.machines(WheelSuspensionBlockEntity.class).isEmpty() : WheelService.hasWheels(ship), ici = ship == vue.vaisseau;
		ShapeOrientation o = ship == null ? vue.corps.sens() : ShipController.controlOrientation(ship);
		Vec3i f = o.north().getUnitVec3i(), h = o.up().getUnitVec3i(), c = f.cross(h);
		Direction[] sens = {o.north(), o.north().getOpposite(), Direction.getApproximateNearest(c.getX(), c.getY(), c.getZ()).getOpposite(),
			Direction.getApproximateNearest(c.getX(), c.getY(), c.getZ()), o.up(), o.up().getOpposite()};
		if (total == 0) {
			if (!roues) rapport.ajouter(vue, PoussFiche.fiche("pouss.aucun", "vaisseau", ship != null && ship.dock().hasLinks() ? Gravite.NOTE : Gravite.ATTENTION, vue.visee).poids(7));
		} else {
			if (control != null && !control.dampeners()) {
				Panne p = PoussFiche.fiche("pouss.amortisseurs", "vaisseau", Gravite.ATTENTION, vue.visee)
					.repare(t("pouss.amortisseurs.repare"), t("pouss.amortisseurs.repare_texte"));
				rapport.ajouter(vue, p.remede(Remede.pilotage(t("bouton.rallumer"), t("pouss.amortisseurs.question"), t("pouss.amortisseurs.suite"), ship, control::dampeners, control::setDampeners, true)));
			}
			if (!roues) sensVides(sens);
			if (!manquentAir.isEmpty()) {
				boolean bloque = false;
				for (int i = 0; i < 6; i++) bloque |= sansAir[i] > 0 && sansAir[i] == poses[i] && !(sens[i] == o.up() && gravite > 0);
				Panne p = ici ? PoussFiche.blocs("pouss.altitude", bloque ? Gravite.ATTENTION : Gravite.NOTE, manquentAir, manquentAir.size())
					: PoussFiche.fiche("pouss.altitude", "vaisseau", bloque ? Gravite.ATTENTION : Gravite.NOTE, vue.visee, manquentAir.size());
				rapport.ajouter(vue, p);
			}
			poids(o.up(), roues);
			freinage(sens);
		}
		gyroscopes(roues);
	}

	private void sensVides(Direction[] sens) {
		MutableComponent noms = null, tuyeres = null;
		boolean grave = false;
		for (int i = 0; i < 6; i++) {
			if (poses[sens[i].ordinal()] > 0 || i == 4 && gravite > 0) continue;
			grave |= i < 4 || gravite == 0;
			noms = ajouter(noms, t("pouss.sens." + SENS[i]));
			if (tuyeres == null) tuyeres = t("pouss.tuyere." + SENS[i ^ 1]);
		}
		if (noms != null) rapport.ajouter(vue, Panne.de(fr.scaddons.creatif.depanneur.Famille.POUSS, "pouss.direction", "vaisseau", grave ? Gravite.ATTENTION : Gravite.NOTE, vue.visee)
			.noms(t("pouss.direction.titre"), t("pouss.direction.court"), t("pouss.direction.etiquette"))
			.texte(t("pouss.direction.cause", noms), t("pouss.direction.geste", tuyeres)).detail(t("pouss.direction.detail")).poids(7));
	}

	private static MutableComponent ajouter(MutableComponent liste, MutableComponent mot) { return liste == null ? mot : liste.append(", ").append(mot); }

	private void poids(Direction haut, boolean roues) {
		int d = haut.ordinal();
		double poids = masse * gravite;
		if (gravite <= 0 || roues && poses[d] == 0) return;
		if (reelle[d] >= poids) {
			if (reelle[d] < poids * 1.1) rapport.ajouter(vue, PoussFiche.fiche("pouss.juste", "vaisseau", Gravite.NOTE, vue.visee));
			return;
		}
		ThrusterTypeBlock bloc = (ThrusterTypeBlock) (air >= 0.5 ? ModBlocks.ATMOSPHERIC_THRUSTER : ModBlocks.ION_THRUSTER);
		ThrusterTypeBlock grand = (ThrusterTypeBlock) (air >= 0.5 ? ModBlocks.LARGE_ATMOSPHERIC_THRUSTER : ModBlocks.LARGE_ION_THRUSTER);
		double manque = poids - reelle[d];
		if (manque > 8 * gain(bloc)) bloc = grand;
		long combien = gain(bloc) > 0 ? (long) Math.ceil(manque / gain(bloc)) : 1;
		Panne p = Panne.de(fr.scaddons.creatif.depanneur.Famille.POUSS, "pouss.trop_lourd", "vaisseau", ship != null && (ship.getMotionState() == ShipEntity.MotionState.ANCHORED || ship.dock().hasLinks()) ? Gravite.NOTE : Gravite.PANNE, vue.visee)
			.noms(t("pouss.trop_lourd.titre"), t("pouss.trop_lourd.court"), t("pouss.trop_lourd.etiquette"))
			.texte(t("pouss.trop_lourd.cause", Textes.nombre(masse / 1000), Textes.nombre(reelle[d] / gravite / 1000)),
				t("pouss.trop_lourd.geste", combien, ((Block) bloc).getName()))
			.detail(t("pouss.trop_lourd.detail")).poids(9);
		// Conséquence : ce qui est déjà posé suffirait, une fois rallumé, remonté ou fini.
		if (pleine[d] >= poids) p.cacheePar("pouss.eteint", "pouss.bride");
		else if (finie[d] >= poids) p.cacheePar("mach.inacheve");
		rapport.ajouter(vue, p);
	}

	private double gain(ThrusterTypeBlock bloc) {
		BlockDefinitions.ThrusterDefinition d = bloc.definition();
		return d.maxThrustN() * bloc.type().efficiency(air) - d.massKg() * gravite;
	}

	private void freinage(Direction[] sens) {
		double pire = Double.MAX_VALUE;
		int ou = -1;
		for (int i = 0; i < 6; i++) {
			if (i >= 4 && gravite > 0) continue;
			// Freiner un mouvement vers i demande de pousser à l'opposé.
			double a = reelle[sens[i ^ 1].ordinal()] / masse;
			if (reelle[sens[i ^ 1].ordinal()] > 0 && a < pire) { pire = a; ou = i; }
		}
		if (ou >= 0 && pire < MASSE_MIN_FREIN)
			rapport.ajouter(vue, PoussFiche.fiche("pouss.freinage", "vaisseau", Gravite.NOTE, vue.visee, t("pouss.sens." + SENS[ou]), Math.round(100 / pire)));
	}

	private void gyroscopes(boolean roues) {
		List<GyroscopeBlockEntity> tous = new ArrayList<>(), eteints = new ArrayList<>();
		if (ship == vue.vaisseau) tous.addAll(vue.machines(GyroscopeBlockEntity.class));
		else if (ship.blockEntityHost() != null) for (SEBlockEntity be : ship.blockEntityHost().blockEntities()) if (be instanceof GyroscopeBlockEntity g) tous.add(g);
		if (tous.isEmpty()) {
			if (!roues && total > 0) rapport.ajouter(vue, PoussFiche.fiche("pouss.sans_gyro", "vaisseau", Gravite.ATTENTION, vue.visee).poids(7));
			return;
		}
		int marchent = 0;
		for (GyroscopeBlockEntity g : tous) {
			if (g.isWorking()) marchent++;
			else if (g.isFunctional()) eteints.add(g);
		}
		if (!eteints.isEmpty() && !roues) {
			// Tout le vaisseau coupé : normal.
			Gravite g2 = marchent == 0 && pousse ? Gravite.ATTENTION : Gravite.NOTE;
			Panne p = ship == vue.vaisseau ? PoussFiche.blocs("pouss.gyro_eteint", g2, eteints, eteints.size())
				: PoussFiche.fiche("pouss.gyro_eteint", "blocs", g2, vue.visee, eteints.size());
			rapport.ajouter(vue, p.repare(t("pouss.gyro_eteint.repare"), t("pouss.gyro_eteint.repare_texte"))
				.remede(Remede.allumer(t("pouss.gyro_eteint.question"), null, eteints)));
		}
		if (marchent == 0) return;
		Matrix3d inertie = ship == null ? new Matrix3d(vue.corps.inertie()) : ship.physicsInertia(new Matrix3d());
		double lourde = Math.max(inertie.m00, Math.max(inertie.m11, inertie.m22)), couple = BlockDefinitions.GYROSCOPE.maxTorqueNm();
		if (lourde > 0 && marchent * couple / lourde < ROTATION_MOLLE)
			rapport.ajouter(vue, PoussFiche.fiche("pouss.gyro_faible", "vaisseau", Gravite.NOTE, vue.visee, (long) Math.ceil(ROTATION_MOLLE * lourde / couple) - marchent));
	}
}
