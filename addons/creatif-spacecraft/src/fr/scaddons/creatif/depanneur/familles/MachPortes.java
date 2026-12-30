package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.door.HangarShutterBlock;
import com.spacecraft.content.block.door.HangarShutterGroups;
import com.spacecraft.content.block.door.ShutterOrientation;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.door.HangarShutterBlockEntity;
import com.spacecraft.content.blockentity.door.SlidingDoorBlockEntity;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Portes coulissantes et volets de hangar. */
final class MachPortes {
	private final Vue vue;
	private final MachFiche fiches;
	private final List<SEBlockEntity> eteintes = new ArrayList<>();
	private final List<SlidingDoorBlockEntity> redstone = new ArrayList<>();
	private final List<BlockPos> obstacles = new ArrayList<>(), inegaux = new ArrayList<>(), decales = new ArrayList<>();
	private final Set<BlockPos> groupes = new HashSet<>();
	private int distance;

	MachPortes(Vue vue, MachFiche fiches) { this.vue = vue; this.fiches = fiches; }

	void noter(SEBlockEntity be) {
		if (!(be instanceof SlidingDoorBlockEntity) && !(be instanceof HangarShutterBlockEntity)) return;
		Vue.Muet muet = vue.muet(be);
		if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return;
		if (muet == Vue.Muet.ETEINT) eteintes.add(be);
		/* La redstone n'existe pas à bord. */
		if (be instanceof SlidingDoorBlockEntity p && vue.vaisseau == null && p.reactsToRedstone()) redstone.add(p);
		if (be instanceof HangarShutterBlockEntity) volet(be.gridPos());
	}

	private void volet(BlockPos pos) {
		if (!(vue.etat(pos).getBlock() instanceof HangarShutterBlock)) return;
		if (groupes.contains(pos)) return;
		List<BlockPos> groupe = HangarShutterGroups.collect(vue.ctx, pos);
		Set<BlockPos> ensemble = new HashSet<>(groupe);
		groupes.add(pos); groupes.addAll(groupe);
		for (BlockPos p : groupe) decale(p, ensemble);
		boolean ouvert = false, melange = false; int longueur = -1;
		for (BlockPos p : groupe) {
			boolean o = vue.etat(p).getValue(HangarShutterBlock.OPEN);
			int l = vue.ctx.getBlockEntity(p) instanceof HangarShutterBlockEntity h ? h.length() : longueur;
			melange |= longueur >= 0 && (l != longueur || o != ouvert);
			ouvert = o; longueur = l;
		}
		if (melange) inegaux.addAll(groupe);
		if (groupe.stream().noneMatch(p -> vue.etat(p).getValue(HangarShutterBlock.OPEN))) return;
		HangarShutterGroups.Obstacle o = HangarShutterGroups.firstObstacle(vue.ctx, groupe);
		if (o != null) { if (obstacles.isEmpty()) distance = o.distance(); obstacles.add(o.cell()); }
	}

	/** Un volet de même sens posé en biais : il a l'air de faire la même porte mais bouge seul. */
	private void decale(BlockPos pos, Set<BlockPos> groupe) {
		ShutterOrientation sens = HangarShutterBlock.orientation(vue.etat(pos));
		Direction large = Direction.fromAxisAndDirection(sens.width(), Direction.AxisDirection.POSITIVE);
		for (Direction.Axis axe : Direction.Axis.values()) {
			if (axe == sens.width()) continue;
			for (int a : new int[] {-1, 1}) for (int b : new int[] {-1, 1}) {
				BlockPos q = pos.relative(large, a).relative(axe, b);
				if (!groupe.contains(q) && HangarShutterBlock.sameDoor(vue.etat(pos), vue.etat(q))) { decales.add(pos); return; }
			}
		}
	}

	void conclure() {
		if (!eteintes.isEmpty()) fiche("mach.porte_eteinte", Gravite.ATTENTION, eteintes.stream().map(SEBlockEntity::gridPos).toList(),
			Remede.allumer(t("mach.porte_eteinte.question", eteintes.size()), t("mach.porte_eteinte.suite"), eteintes), eteintes.size());
		if (!obstacles.isEmpty()) fiche("mach.volet_obstacle", Gravite.ATTENTION, obstacles, null, distance);
		if (!inegaux.isEmpty()) fiche("mach.volet_inegal", Gravite.NOTE, inegaux, null, inegaux.size());
		if (!decales.isEmpty()) fiche("mach.volet_decale", Gravite.NOTE, decales, null, decales.size());
		if (!redstone.isEmpty()) fiche("mach.porte_redstone", Gravite.NOTE, redstone.stream().map(SEBlockEntity::gridPos).toList(),
			Remede.reglages(Textes.t("bouton.regler"), t("mach.porte_redstone.question", redstone.size()), null,
				redstone.stream().map(p -> new Remede.Reglage<>(p, p::reactsToRedstone, p::setReactsToRedstone, false)).toList()), redstone.size());
	}

	private void fiche(String code, Gravite gravite, List<BlockPos> cases, Remede remede, int n) {
		fiches.ajouter(code, code, "portes", gravite, cases, remede, n);
	}
}
