package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.forcefield.ForceFieldFrameBlockEntity;
import com.spacecraft.forcefield.ForceFieldPlane;
import com.spacecraft.forcefield.ForceFieldSettings;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Vue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/** Cadres de champ de force : chaque groupe de cadres qui se touchent doit faire au moins un tour fermé et plat. */
final class DefChamp {
	/** En dessous, c'est sûrement un cadre en cours de pose. */
	private static final int TOUR_COMMENCE = 6;
	private final Vue vue;
	private final MachFiche fiches;
	private final Map<BlockPos, ForceFieldFrameBlockEntity> cadres = new LinkedHashMap<>();
	private final List<BlockPos> ouverts = new ArrayList<>(), bouts = new ArrayList<>(), grands = new ArrayList<>(), plats = new ArrayList<>(), obstacles = new ArrayList<>();
	private final List<ForceFieldFrameBlockEntity> eteints = new ArrayList<>();

	DefChamp(Vue vue, MachFiche fiches) { this.vue = vue; this.fiches = fiches; }

	void noter(ForceFieldFrameBlockEntity cadre) {
		Vue.Muet muet = vue.muet(cadre);
		if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return;
		cadres.put(cadre.gridPos(), cadre);
		if (muet == Vue.Muet.ETEINT && cadre.fieldCount() > 0) eteints.add(cadre);
	}

	/** Un groupe à la fois, puis une recherche de tour par pas. */
	Etape chercher() {
		return new Etape() {
			private java.util.Iterator<BlockPos> suite;
			private final LongOpenHashSet vus = new LongOpenHashSet();
			private @Nullable Groupe groupe;

			@Override public boolean avancer(long fin) {
				if (suite == null) suite = cadres.keySet().iterator();
				do {
					if (groupe != null) { if (groupe.pas()) groupe = null; }
					else if (!suite.hasNext()) return true;
					else {
						BlockPos p = suite.next();
						if (vus.add(p.asLong())) groupe = new Groupe(p, vus);
					}
				} while (System.nanoTime() < fin);
				return false;
			}
		};
	}

	private final class Groupe {
		private final List<BlockPos> membres = new ArrayList<>();
		private final ArrayDeque<BlockPos> departs = new ArrayDeque<>();
		private final ArrayDeque<Direction.Axis> axes = new ArrayDeque<>();
		private final LongOpenHashSet[] essayes = {new LongOpenHashSet(), new LongOpenHashSet(), new LongOpenHashSet()};
		private @Nullable BlockPos obstacle;
		private boolean inconnu;

		/** Les coins d'un tour ne sont pas obligatoires : les cadres en diagonale sont du même groupe. */
		Groupe(BlockPos premier, LongOpenHashSet vus) {
			ArrayDeque<BlockPos> file = new ArrayDeque<>(List.of(premier));
			boolean leve = false;
			while (!file.isEmpty()) {
				BlockPos p = file.poll(); membres.add(p);
				leve |= cadres.get(p).fieldCount() > 0;
				for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) if (cadres.containsKey(q) && vus.add(q.asLong())) file.add(q.immutable());
			}
			if (leve) return;
			for (BlockPos p : membres) for (Direction.Axis axe : Direction.Axis.values()) for (Direction cote : ForceFieldPlane.sides(axe)) { departs.add(p.relative(cote)); axes.add(axe); }
			if (departs.isEmpty()) inconnu = true;
		}

		private boolean dedans(BlockPos p) {
			for (Direction.Axis a : Direction.Axis.values()) {
				int bas = Integer.MAX_VALUE, haut = Integer.MIN_VALUE, v = p.get(a);
				for (BlockPos m : membres) { bas = Math.min(bas, m.get(a)); haut = Math.max(haut, m.get(a)); }
				if (v < bas || v > haut) return false;
			}
			return true;
		}

		/** Vrai quand le groupe est jugé. */
		boolean pas() {
			if (departs.isEmpty()) { juger(); return true; }
			BlockPos depart = departs.poll(); Direction.Axis axe = axes.poll();
			if (!essayes[axe.ordinal()].add(depart.asLong()) || !(vue.etat(depart).isAir())) return false;
			ForceFieldPlane.Search s = ForceFieldPlane.find(depart, axe, ForceFieldSettings.MAX_SIDE.get(), at -> vue.vaisseau != null || vue.niveau.isLoaded(at), vue.ctx::getBlockState);
			if (s.plane() != null) return true;
			inconnu |= s.unloaded();
			// Un tour ouvert laisse la recherche filer dehors, jusqu'à la coque : seul un bloc dans le tour le gêne.
			if (s.obstacle() != null && dedans(s.obstacle())) obstacle = s.obstacle();
			if (s.touched() != null) essayes[axe.ordinal()].addAll(s.touched());
			return false;
		}

		private void juger() {
			if (axes.isEmpty() && membres.stream().anyMatch(p -> cadres.get(p).fieldCount() > 0)) return;
			if (inconnu) return;
			if (obstacle != null) { obstacles.add(obstacle); return; }
			int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
			for (BlockPos p : membres) {
				int[] v = {p.getX(), p.getY(), p.getZ()};
				for (int i = 0; i < 3; i++) { min[i] = Math.min(min[i], v[i]); max[i] = Math.max(max[i], v[i]); }
			}
			int large = 0, epais = 0;
			for (int i = 0; i < 3; i++) { large = Math.max(large, max[i] - min[i] - 1); if (max[i] > min[i] + 1) epais++; }
			if (membres.size() < TOUR_COMMENCE) bouts.addAll(membres);
			else if (large > ForceFieldSettings.MAX_SIDE.get()) grands.addAll(membres);
			else (epais == 3 ? plats : ouverts).addAll(membres);
		}
	}

	void conclure() {
		if (!obstacles.isEmpty()) fiche("def.champ_obstrue", Gravite.ATTENTION, obstacles, null);
		if (!ouverts.isEmpty()) fiche("def.champ_ouvert", Gravite.ATTENTION, ouverts, null);
		if (!grands.isEmpty()) fiche("def.champ_grand", Gravite.ATTENTION, grands, null, ForceFieldSettings.MAX_SIDE.get());
		if (!plats.isEmpty()) fiche("def.champ_plat", Gravite.ATTENTION, plats, null);
		if (!bouts.isEmpty()) fiche("def.champ_commence", Gravite.NOTE, bouts, null);
		if (!eteints.isEmpty()) fiche("def.champ_eteint", Gravite.NOTE, eteints.stream().map(SEBlockEntity::gridPos).toList(),
			Remede.allumer(t("def.champ_eteint.question"), t("def.champ_eteint.suite"), eteints));
	}

	private void fiche(String code, Gravite gravite, List<BlockPos> cases, @Nullable Remede remede, Object... quoi) {
		fiches.ajouter(code, code, "champ", gravite, cases, remede, quoi);
	}
}
