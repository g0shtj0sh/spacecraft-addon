package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.access.AccessRules;
import com.spacecraft.access.ContainerOwnership;
import com.spacecraft.content.block.ship.ControlSeat;
import com.spacecraft.content.block.ship.RemoteControlBlock;
import com.spacecraft.content.blockentity.mech.WheelSuspensionBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.forcefield.ForceFieldBlock;
import com.spacecraft.grid.GridMembership;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.assembly.ShipDisassembler;
import com.spacecraft.ship.assembly.ShipOperationResult;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Vue;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.ship.physics.BlockMass;
import com.spacecraft.ship.physics.MassProperties;
import com.spacecraft.ship.control.SeatFrame;
import fr.scaddons.creatif.depanneur.Decollage;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Une construction au sol qui a un poste : pas assemblée, et ce qui ferait refuser ou rater l'assemblage. Parcours du monde refait en lecture. */
final class AssemBase {
	/** Au-delà, on ne cherche plus les morceaux séparés (boîte trop grande). */
	private static final long BOITE_MAX = 120_000;

	private final Vue vue;
	private final Rapport rapport;
	private BlockPos poste;
	private final LongLinkedOpenHashSet lies = new LongLinkedOpenHashSet();
	private final LongArrayFIFOQueue file = new LongArrayFIFOQueue();
	private final Set<BlockPos> refuses = new LinkedHashSet<>(), interdits = new LinkedHashSet<>(), ordinaires = new LinkedHashSet<>(), separes = new LinkedHashSet<>();
	private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
	private Component raisonAcces, nomRefuse;
	private boolean nonChargee, tronque;
	/** « Décollage » : la masse que le jeu donnera au vaisseau, calculée comme lui. */
	private final MassProperties masse = new MassProperties();

	private AssemBase(Vue vue, Rapport rapport) { this.vue = vue; this.rapport = rapport; }

	static List<Etape> etapes(Vue vue, Rapport rapport) {
		AssemBase b = new AssemBase(vue, rapport);
		return List.of(
			Etape.pourChaque(vue::cases, (Long c) -> {
				if (b.poste != null) return;
				BlockPos pos = BlockPos.of(c);
				BlockState etat = vue.etat(pos);
				if (ControlSeat.isOperationalSeat(etat) && !ControlSeat.isPassengerSeat(etat) || etat.getBlock() instanceof RemoteControlBlock) b.partir(pos);
			}),
			Etape.tantQue(b::avancer),
			// Sans poste, rien ne s'assemble : on pèse la construction entière.
			Etape.pourChaque(() -> vue.decollage && b.poste == null ? vue.cases() : LongList.of(), (Long c) -> b.peser(BlockPos.of(c), vue.etat(BlockPos.of(c)))),
			b.separes(),
			Etape.une(b::corps),
			Etape.une(b::conclure));
	}

	private void partir(BlockPos pos) {
		if (!vue.niveau.getBlockState(pos).is(GridMembership.GRID_MEMBER)) return;
		poste = pos;
		lies.add(pos.asLong());
		file.enqueue(pos.asLong());
	}

	private boolean avancer() {
		if (file.isEmpty()) return false;
		if (lies.size() > GridMembership.MAX_GRID_BLOCKS) { tronque = true; return false; }
		BlockPos pos = BlockPos.of(file.dequeueLong());
		BlockState etat = vue.niveau.getBlockState(pos);
		minX = Math.min(minX, pos.getX()); minY = Math.min(minY, pos.getY()); minZ = Math.min(minZ, pos.getZ());
		maxX = Math.max(maxX, pos.getX()); maxY = Math.max(maxY, pos.getY()); maxZ = Math.max(maxZ, pos.getZ());
		if (vue.decollage) peser(pos, etat);
		if (!ShipAssembler.isEmbeddable(etat, vue.niveau, pos)) { refuses.add(pos); if (nomRefuse == null) nomRefuse = etat.getBlock().getName(); }
		if (!BuiltInRegistries.BLOCK.getKey(etat.getBlock()).getNamespace().equals("spacecraft")) ordinaires.add(pos);
		if (!vue.niveau.mayInteract(vue.joueur, pos)) interdire(pos, Component.translatable("message.spacecraft.ship.protected", pos.toShortString()));
		else if (etat.hasBlockEntity()) {
			BlockEntity be = vue.niveau.getBlockEntity(pos);
			var proprietaire = be == null ? null : ContainerOwnership.owner(be);
			if (!AccessRules.mayAccess(vue.joueur, proprietaire)) interdire(pos, etat.getBlock().getName());
		}
		for (Direction d : Direction.values()) {
			BlockPos voisin = pos.relative(d);
			if (lies.contains(voisin.asLong()) || !vue.niveau.isInValidBounds(voisin)) continue;
			if (!ShipAssembler.isBlockTicking(vue.niveau, voisin)) { nonChargee = true; continue; }
			if (vue.niveau.getBlockState(voisin).is(GridMembership.GRID_MEMBER)) { lies.add(voisin.asLong()); file.enqueue(voisin.asLong()); }
		}
		return true;
	}

	private void peser(BlockPos pos, BlockState etat) { masse.add(pos.getX(), pos.getY(), pos.getZ(), BlockMass.of(etat)); }

	private void corps() {
		if (!vue.decollage || masse.mass() <= 0) return;
		// Les têtes de rotor ou de piston sont déjà des vaisseaux à part : le jeu les compte dans le même corps.
		double tetes = 0;
		for (var m : vue.construction.members()) if (m.grid() != vue.ctx.grid() && m.context().ship().orElse(null) instanceof ShipEntity s && Decollage.coque(vue.construction, m.context()).grid() == vue.ctx.grid()) tetes += s.getMass();
		BlockState etat = poste == null ? null : vue.niveau.getBlockState(poste);
		ShapeOrientation sens = etat == null ? ShapeOrientation.NORTH_UP : etat.getBlock() instanceof RemoteControlBlock ? RemoteControlBlock.frame(etat) : SeatFrame.orientation(etat);
		vue.corps = new Vue.Corps(masse.mass() + tetes, masse.inertiaAboutCenterOfMass(new Matrix3d()), sens, masse.centerOfMass(new Vector3d()).y);
	}

	private void interdire(BlockPos pos, Component raison) { interdits.add(pos); if (raisonAcces == null) raisonAcces = raison; }

	private Etape separes() {
		int[] i = {0};
		return Etape.tantQue(() -> {
			if (poste == null || tronque || lies.size() > ShipSettings.assemblyLimit()) return false;
			long lx = maxX - minX + 3, ly = maxY - minY + 3, lz = maxZ - minZ + 3, volume = lx * ly * lz;
			if (volume > BOITE_MAX) return false;
			for (int n = 0; n < 32 && i[0] < volume; n++, i[0]++) {
				BlockPos pos = new BlockPos((int) (minX - 1 + i[0] % lx), (int) (minY - 1 + i[0] / lx % ly), (int) (minZ - 1 + i[0] / (lx * ly)));
				if (lies.contains(pos.asLong()) || !ShipAssembler.isBlockTicking(vue.niveau, pos)) continue;
				BlockState etat = vue.niveau.getBlockState(pos);
				if (!etat.isAir() && etat.is(GridMembership.GRID_MEMBER) && !ForceFieldBlock.is(etat)
					&& BuiltInRegistries.BLOCK.getKey(etat.getBlock()).getNamespace().equals("spacecraft")) separes.add(pos);
			}
			return i[0] < volume;
		});
	}

	private void conclure() {
		if (poste == null) return;
		boolean mobile = !vue.machines(ThrusterBlockEntity.class).isEmpty() || !vue.machines(WheelSuspensionBlockEntity.class).isEmpty();
		Gravite refus = mobile ? Gravite.PANNE : Gravite.NOTE;
		int limite = ShipSettings.assemblyLimit();
		boolean possible = true;
		if (lies.size() > limite) {
			possible = false;
			Object total = tronque ? "> " + GridMembership.MAX_GRID_BLOCKS : lies.size();
			rapport.ajouter(vue, AssemFiche.fiche("assem.trop_gros", "base", refus, poste, total, limite).detail(t("assem.trop_gros.detail", ordinaires.size())).forme(Forme.boite(Forme.ROUGE, poste)));
		}
		if (!refuses.isEmpty()) {
			possible = false;
			rapport.ajouter(vue, AssemFiche.boites("assem.bloc_refuse", refus, refuses, nomRefuse).detail(t("assem.bloc_refuse.detail", refuses.size())));
		}
		if (!interdits.isEmpty()) {
			possible = false;
			rapport.ajouter(vue, AssemFiche.boites("assem.acces", refus, interdits, raisonAcces));
		}
		if (nonChargee) {
			possible = false;
			rapport.ajouter(vue, AssemFiche.fiche("assem.zone", "base", Gravite.NOTE, poste));
		}
		if (!separes.isEmpty()) rapport.ajouter(vue, AssemFiche.boites("assem.separes", Gravite.NOTE, separes, separes.size()));
		if (!ordinaires.isEmpty()) rapport.ajouter(vue, AssemFiche.boites("assem.colles", Gravite.NOTE, ordinaires, ordinaires.size()));
		Panne p = AssemFiche.fiche("assem.pas_assemble", "base", mobile ? Gravite.ATTENTION : Gravite.NOTE, poste).forme(Forme.boite(Forme.ORANGE, poste)).poids(9);
		if (possible) AssemFiche.repare(p, "assem.pas_assemble").remede(assembler(poste, ordinaires.size()));
		rapport.ajouter(vue, p);
	}

	private static Remede assembler(BlockPos poste, int colles) {
		return Remede.libre(t("assem.pas_assemble.bouton"), colles == 0 ? t("assem.pas_assemble.question") : t("assem.pas_assemble.question_colles", colles), t("assem.pas_assemble.suite"), List.of(), (joueur, vue) -> {
			Component non = Droits.outil(joueur);
			if (non != null) return Remede.Resultat.refus(non);
			if (Vec3.atCenterOf(poste).distanceToSqr(joueur.position()) > Droits.PORTEE * Droits.PORTEE) return Remede.Resultat.refus(t("refus.loin"));
			ShipOperationResult r = ShipAssembler.assemble(joueur.level(), poste, joueur);
			if (!r.success()) return Remede.Resultat.refus(r.message());
			ShipEntity ship = r.ship();
			if (ship == null) return Remede.Resultat.fait(null);
			BlockPos bord = BlockPos.containing(ship.getTransform().toLocal(Vec3.atCenterOf(poste)));
			BlockPos[] auSol = {poste};
			return Remede.Resultat.change(j -> {
				if (ship.isRemoved()) return t("annuler.change");
				Component refus = Droits.piloter(j, ship);
				if (refus != null) return refus;
				if (Droits.loin(j, ship.gridContext(), bord)) return t("refus.loin");
				BlockPos ou = BlockPos.containing(ship.getTransform().toWorld(Vec3.atCenterOf(bord)));
				ShipOperationResult retour = ShipDisassembler.disassemble(ship, j);
				if (!retour.success()) return retour.message();
				auSol[0] = ou;
				return null;
			}, new Remede.Cible(ship.getId(), bord), () -> new Remede.Cible(-1, auSol[0]));
		});
	}
}
