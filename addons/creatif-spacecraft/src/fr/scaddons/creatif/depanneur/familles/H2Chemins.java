package fr.scaddons.creatif.depanneur.familles;

import com.spacecraft.content.block.door.HangarShutterBlock;
import com.spacecraft.content.block.door.HangarShutterCurtainBlock;
import com.spacecraft.content.block.door.SlidingDoorBlock;
import com.spacecraft.content.block.logistics.ConveyorTubeBlock;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import com.spacecraft.registry.ModBlocks;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Vue;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Le plus court chemin de tubes d'un réseau à un autre, par les cases libres, un pas à la fois. */
final class H2Chemins {
	private static final Direction[] DIRS = Direction.values();
	private static final int LONGUEUR = 48, CASES = 8_000;

	private final Vue vue;
	/** Tuyères, portes et leur seuil, course des volets, abords des sièges et des sorties. */
	private final LongOpenHashSet interdites = new LongOpenHashSet();
	/** Par colonne, le bloc le plus haut : en dessous, on est à l'abri, donc peut-être là où l'on marche. */
	private final Long2IntOpenHashMap toits = new Long2IntOpenHashMap();
	private int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
	/** Cases qui portent un bloc de convoyeur. */
	final List<BlockPos> convoyeurs = new ArrayList<>();

	H2Chemins(Vue vue) { this.vue = vue; toits.defaultReturnValue(Integer.MIN_VALUE); }

	void noter(long c) {
		BlockPos p = BlockPos.of(c);
		x0 = Math.min(x0, p.getX() - 1); y0 = Math.min(y0, p.getY() - 1); z0 = Math.min(z0, p.getZ() - 1);
		x1 = Math.max(x1, p.getX() + 1); y1 = Math.max(y1, p.getY() + 1); z1 = Math.max(z1, p.getZ() + 1);
		BlockState e = vue.etat(p);
		long col = BlockPos.asLong(p.getX(), 0, p.getZ());
		toits.put(col, Math.max(toits.get(col), p.getY()));
		if (e.getBlock() instanceof ConveyorConnectable) convoyeurs.add(p);
		if (e.getBlock() instanceof SlidingDoorBlock || e.getBlock() instanceof DoorBlock || e.getBlock() instanceof TrapDoorBlock
			|| e.getBlock() instanceof FenceGateBlock || e.getBlock() instanceof HangarShutterCurtainBlock) seuil(p);
		if (e.getBlock() instanceof HangarShutterBlock) {
			Direction sortie = HangarShutterBlock.orientation(e).exit();
			for (int k = 1; k <= HangarShutterBlock.MAX_LENGTH; k++) {
				BlockPos q = p.relative(sortie, k);
				BlockState v = vue.etat(q);
				if (!v.isAir() && !v.is(ModBlocks.HANGAR_SHUTTER_CURTAIN) && !v.is(ModBlocks.HANGAR_SHUTTER)) break;
				seuil(q);
			}
		}
	}

	/** Ni dans l'ouverture ni juste devant. */
	private void seuil(BlockPos p) {
		interdites.add(p.asLong());
		for (Direction d : DIRS) interdites.add(p.relative(d).asLong());
	}

	/** Autour d'un siège ou d'une salle médicale : on s'y lève et on y réapparaît. */
	void poste(List<BlockPos> cases) {
		for (BlockPos c : cases) for (BlockPos p : BlockPos.betweenClosed(c.offset(-1, -1, -1), c.offset(1, 1, 1))) interdites.add(p.asLong());
	}

	/** Pas de tube devant une tuyère. */
	void tuyere(ThrusterBlockEntity t) {
		for (BlockPos c : AirFuites.cellules(vue, t.gridPos())) for (int k = 1; k <= 3; k++) interdites.add(c.relative(t.nozzle(), k).asLong());
	}

	private static BlockState tube() { return ModBlocks.CONVEYOR_TUBE.defaultBlockState().setValue(BuildStage.PROPERTY, BuildStage.COMPLETE); }

	/** Les tubes à poser, raccordés entre eux et à ce qui les entoure. */
	List<Remede.Pose> poses(LongOpenHashSet neufs) {
		List<Remede.Pose> l = new ArrayList<>(neufs.size());
		for (long c : neufs) {
			BlockPos p = BlockPos.of(c);
			l.add(new Remede.Pose(p, ConveyorTubeBlock.withConnections(tube(), d -> neufs.contains(p.relative(d).asLong()) ? tube() : vue.etat(p.relative(d)))));
		}
		return l;
	}

	/** @param strict pour un bouton : contre la structure, et jamais là où l'on marche à l'abri */
	private boolean libre(BlockPos p, boolean strict) {
		if (p.getX() < x0 || p.getY() < y0 || p.getZ() < z0 || p.getX() > x1 || p.getY() > y1 || p.getZ() > z1) return false;
		BlockState e = vue.etat(p);
		if (pasFini(e)) return true;
		if (!e.isAir() || interdites.contains(p.asLong())) return false;
		return !strict || contre(p) && !passage(p);
	}

	private boolean contre(BlockPos p) {
		for (Direction d : DIRS) if (!vue.etat(p.relative(d)).isAir()) return true;
		return false;
	}

	/** Sous un toit, à hauteur de pieds ou de tête au-dessus d'un sol. */
	private boolean passage(BlockPos p) {
		if (toits.get(BlockPos.asLong(p.getX(), 0, p.getZ())) <= p.getY()) return false;
		boolean sol = !vue.etat(p.below()).isAir();
		return sol ? vue.etat(p.above()).isAir() : !vue.etat(p.below(2)).isAir();
	}

	/** Un tube déjà là mais pas fini : le chemin passe dessus, Machines s'en occupe. */
	private static boolean pasFini(BlockState e) { return (e.is(ModBlocks.CONVEYOR_TUBE) || e.is(ModBlocks.CONVEYOR_JUNCTION)) && !BuildStage.isOperational(e); }

	/** Un tube voisin qui ne se raccorde pas : la face n'a pas de prise. */
	boolean tubeContre(List<BlockPos> cases) {
		for (BlockPos c : cases) for (Direction d : DIRS) {
			BlockState v = vue.etat(c.relative(d));
			if ((v.is(ModBlocks.CONVEYOR_TUBE) || v.is(ModBlocks.CONVEYOR_JUNCTION)) && BuildStage.isOperational(v) && !ConveyorConnectable.linked(vue.etat(c), d, v)) return true;
		}
		return false;
	}

	/** @param trajet de la machine au réseau visé @param neufs les cases où ajouter un tube */
	record Route(List<BlockPos> trajet, List<BlockPos> neufs) {}

	final class Recherche {
		private final Predicate<BlockPos> but;
		private final LongOpenHashSet prevus;
		private final boolean strict;
		private final Long2LongOpenHashMap parents = new Long2LongOpenHashMap();
		private final LongArrayList file = new LongArrayList();
		private int tete;
		@Nullable Route route;

		/** @param prevus tubes déjà prévus par un chemin précédent : les rejoindre suffit */
		Recherche(List<BlockPos> departs, Predicate<BlockPos> but, LongOpenHashSet prevus, boolean strict) {
			this.but = but; this.prevus = prevus; this.strict = strict;
			for (BlockPos c : departs) {
				BlockState e = vue.etat(c);
				for (Direction d : DIRS) {
					BlockPos n = c.relative(d);
					if (ConveyorConnectable.connects(e, d) && (prevus.contains(n.asLong()) || libre(n, strict)) && ConveyorConnectable.linked(e, d, tube()) && !parents.containsKey(n.asLong())) { parents.put(n.asLong(), c.asLong()); file.add(n.asLong()); }
				}
			}
		}

		/** Une case ; faux quand c'est fini. */
		boolean pas() {
			if (tete >= file.size() || file.size() > CASES) return false;
			BlockPos ici = BlockPos.of(file.getLong(tete++));
			if (prevus.contains(ici.asLong())) { finir(BlockPos.of(parents.get(ici.asLong())), ici); return false; }
			for (Direction d : DIRS) {
				BlockPos n = ici.relative(d);
				BlockState e = vue.etat(n);
				if (e.getBlock() instanceof ConveyorConnectable && !pasFini(e) && but.test(n) && ConveyorConnectable.linked(tube(), d, e)) { finir(ici, n); return false; }
				if (!parents.containsKey(n.asLong()) && (prevus.contains(n.asLong()) || libre(n, strict))) { parents.put(n.asLong(), ici.asLong()); file.add(n.asLong()); }
			}
			return true;
		}

		private void finir(BlockPos dernier, BlockPos cible) {
			List<BlockPos> trajet = new ArrayList<>(List.of(cible));
			long c = dernier.asLong();
			while (parents.containsKey(c) && trajet.size() <= LONGUEUR) { trajet.add(BlockPos.of(c)); c = parents.get(c); }
			if (trajet.size() > LONGUEUR) return;
			trajet.add(BlockPos.of(c));
			Collections.reverse(trajet);
			route = new Route(trajet, trajet.stream().filter(p -> vue.etat(p).isAir()).toList());
		}
	}
}
