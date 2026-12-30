package fr.scaddons.creatif.depanneur.familles;

import fr.scaddons.creatif.depanneur.Forme;
import com.spacecraft.ship.dock.DockingService;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.network.payload.PilotStatusPayload;
import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.ship.LandingGearBlock;
import com.spacecraft.content.block.ship.LargeLandingGearBlock;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.forcefield.ForceFieldBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.control.ShipController;
import com.spacecraft.ship.joint.JointConversion;
import com.spacecraft.ship.assembly.LocalMapping;
import com.spacecraft.ship.math.AxisRotation;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.ship.physics.GravityField;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;

/** Le vaisseau déjà assemblé : penché, désassemblage gêné, trains mal tournés. Des notes : rien ne dit que le joueur veut le désassembler. */
final class AssemVol {
	private AssemVol() {}

	static List<Etape> etapes(Vue vue, Rapport rapport, ShipEntity ship) {
		ShipTransform pose = ship.getTransform();
		Vector3d haut = pose.rotation().transform(new Vector3d(0, 1, 0));
		double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, haut.y))));
		boolean pose0 = ship.isParked() && !ship.isAnchored();
		List<Etape> etapes = new ArrayList<>();
		etapes.add(Etape.une(() -> {
			if (angle > 10 && GravityField.magnitude(vue.niveau, ship.getY()) > 0)
				rapport.ajouter(vue, AssemFiche.fiche("assem.penche", "vaisseau", Gravite.NOTE, vue.visee, Math.round(angle)));
		}));
		etapes.add(trains(vue, rapport, ship));
		if (!pose0) return etapes;

		// Même pose que le désassemblage : orientation d'axe la plus proche, ancrée sur le premier bloc.
		AxisRotation rotation = AxisRotation.nearest(pose.rotation());
		BlockPos[] ancres = new BlockPos[2];
		Set<BlockPos> prises = new LinkedHashSet<>();
		etapes.add(Etape.pourChaque(vue::cases, (Long c) -> {
			BlockPos local = BlockPos.of(c);
			if (ancres[0] == null) {
				Vector3d m = rotation.transform(local.getX() + 0.5 - pose.centerOfMass().x(), local.getY() + 0.5 - pose.centerOfMass().y(),
					local.getZ() + 0.5 - pose.centerOfMass().z(), new Vector3d()).add(pose.position());
				ancres[0] = local;
				ancres[1] = BlockPos.containing(m.x, m.y, m.z);
			}
			BlockPos cible = ancres[1].offset(rotation.apply(local.getX() - ancres[0].getX(), local.getY() - ancres[0].getY(), local.getZ() - ancres[0].getZ()));
			if (!ShipAssembler.isBlockTicking(vue.niveau, cible)) return;
			BlockState la = vue.niveau.getBlockState(cible);
			boolean pris = !la.isAir() && !ForceFieldBlock.is(la) && (!la.canBeReplaced() || la.hasBlockEntity() || la.getFluidState().isSource());
			if ((pris || !vue.niveau.mayInteract(vue.joueur, cible)) && prises.size() < 64) prises.add(local);
		}));
		etapes.add(Etape.une(() -> {
			if (!prises.isEmpty()) rapport.ajouter(vue, AssemFiche.boites("assem.desassemblage", Gravite.NOTE, prises, prises.size()));
			else if (vue.principale && ancres[0] != null) {
				BlockPos tourne = rotation.apply(ancres[0].getX(), ancres[0].getY(), ancres[0].getZ());
				Component refus = JointConversion.planDisassembly(vue.niveau, ship, new LocalMapping(rotation, ancres[1].subtract(tourne)), vue.joueur).refusal();
				if (refus != null) rapport.ajouter(vue, AssemFiche.fiche("assem.desassemblage_bras", "vaisseau", Gravite.NOTE, vue.visee, refus));
			}
		}));
		return etapes;
	}

	private static Etape trains(Vue vue, Rapport rapport, ShipEntity ship) {
		boolean poste = vue.principale && ship.seats().hasControls(), pret = (DockingService.hudFlags(ship) & PilotStatusPayload.GEAR_READY) != 0;
		if (!poste && !pret) return Etape.une(() -> {});
		Direction bas = poste ? ShipController.controlOrientation(ship).up().getOpposite() : Direction.DOWN;
		List<BlockPos> trains = new ArrayList<>();
		boolean[] bon = {false};
		var scan = Etape.pourChaque(vue::cases, (Long c) -> {
			BlockPos pos = BlockPos.of(c);
			BlockState etat = vue.etat(pos);
			if (!(etat.getBlock() instanceof LandingGearBlock || etat.getBlock() instanceof LargeLandingGearBlock)) return;
			trains.add(pos);
			bon[0] |= SEBlock.facing(etat) == bas;
		});
		return fin -> {
			if (!scan.avancer(fin)) return false;
			if (pret) trains.stream().filter(p -> ship.dock().linkAt(DockLink.Kind.GEAR, p) == null).findFirst()
				.ifPresent(p -> rapport.ajouter(vue, AssemFiche.fiche("assem.plaque_prete", "liens", Gravite.NOTE, p).forme(Forme.boite(Forme.VERT, p))));
			if (poste && !trains.isEmpty() && !bon[0]) rapport.ajouter(vue, AssemFiche.boites("assem.train_sens", Gravite.NOTE, trains));
			return true;
		};
	}
}
