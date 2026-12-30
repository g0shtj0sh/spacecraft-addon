package fr.scaddons.creatif.depanneur.familles;

import com.spacecraft.content.block.door.HangarShutterBlock;
import com.spacecraft.content.block.door.SlidingDoorBlock;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.pressure.AirtightProfile;
import com.spacecraft.pressure.Airtightness;
import com.spacecraft.pressure.PressureHooks;
import com.spacecraft.pressure.PressureSettings;
import com.spacecraft.pressure.RoomSpace;
import com.spacecraft.pressure.ship.ShipRoomSpace;
import com.spacecraft.pressure.world.WorldRoomSpace;
import com.spacecraft.registry.ModBlocks;
import fr.scaddons.creatif.depanneur.Vue;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** La coque vue par l'air : ce qui est dedans, les portes, et le parcours depuis une case jusqu'à la sortie, un pas à la fois. */
final class AirFuites {
	/** Sortes de trou. */
	static final int VIDE = 0, VOULU = 1, PORTE = 2, INACHEVE = 3, FORME = 4, PAS_ETANCHE = 5;
	/** Au-delà, ce n'est plus une fuite mais un grand ouvert. */
	static final int TROUS_MAX = 48;
	private static final Direction[] DIRS = Direction.values();

	private final Vue vue;
	private final RoomSpace espace;
	/** Par axe et par ligne : la plus petite et la plus grande coordonnée qui porte un bloc qui arrête l'air. */
	private final Long2LongOpenHashMap[] lignes = {new Long2LongOpenHashMap(), new Long2LongOpenHashMap(), new Long2LongOpenHashMap()};
	/** Course d'un volet ouvert ; cases devant les tuyères et sous un volet fermé : on n'y pose rien. */
	private final LongOpenHashSet courses = new LongOpenHashSet(), interdites = new LongOpenHashSet();

	AirFuites(Vue vue) {
		this.vue = vue;
		this.espace = vue.vaisseau != null ? new ShipRoomSpace(vue.vaisseau.getStorage()) : new WorldRoomSpace(vue.niveau);
	}

	/** Une case de la grille : ses lignes, et la course d'un volet. */
	void noter(long c) {
		BlockPos pos = BlockPos.of(c);
		BlockState etat = vue.etat(pos);
		if (Airtightness.profile(etat) != AirtightProfile.EMPTY) borner(pos);
		if (!(etat.getBlock() instanceof HangarShutterBlock)) return;
		// Volet fermé trop court : un vrai trou, mais à régler sur le volet, pas à murer.
		LongOpenHashSet ou = etat.getValue(HangarShutterBlock.OPEN) ? courses : interdites;
		Direction sortie = HangarShutterBlock.orientation(etat).exit();
		for (int k = 1; k <= HangarShutterBlock.MAX_LENGTH; k++) {
			BlockPos p = pos.relative(sortie, k);
			if (vue.etat(p).isAir()) ou.add(p.asLong());
			else if (!vue.etat(p).is(ModBlocks.HANGAR_SHUTTER) && Airtightness.profile(vue.etat(p)).wall()) break;
		}
	}

	/** Une case par où passe une porte, une trappe ou un volet ouvert. */
	boolean porte(long c) {
		if (courses.contains(c)) return true;
		BlockState e = vue.etat(BlockPos.of(c));
		Block b = e.getBlock();
		if (b instanceof SlidingDoorBlock) return e.getValue(SlidingDoorBlock.OPEN) || e.getValue(SlidingDoorBlock.PHASE) > 0;
		return (b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock) && e.getValue(BlockStateProperties.OPEN);
	}

	/** Toute l'ouverture qui contient cette case de porte. */
	LongArrayList passage(long depart) {
		LongArrayList l = new LongArrayList(); LongOpenHashSet vu = new LongOpenHashSet();
		l.add(depart); vu.add(depart);
		for (int i = 0; i < l.size() && l.size() < 512; i++) for (Direction d : DIRS) { long n = BlockPos.offset(l.getLong(i), d); if (vu.add(n) && porte(n)) l.add(n); }
		return l;
	}

	/** Un trou d'une seule case : du vide d'un seul axe au plus. Une porte sans battant, une trappe ou une baie touche du vide sur deux axes. */
	boolean isole(BlockPos p) {
		for (Direction.Axis axe : Direction.Axis.values()) {
			boolean tient = true;
			for (Direction d : DIRS) if (d.getAxis() != axe && vue.etat(p.relative(d)).isAir()) tient = false;
			if (tient) return true;
		}
		return false;
	}

	static boolean dehorsRespirable(Vue vue, BlockPos p) {
		Vec3 m = vue.ctx.toWorld(Vec3.atCenterOf(p));
		return PressureHooks.environment().breathable(vue.niveau, m.x, m.y, m.z);
	}

	/** Devant les tuyères, rien ne se pose. */
	void tuyere(ThrusterBlockEntity t) {
			for (BlockPos c : cellules(vue, t.gridPos())) for (int k = 1; k <= 3; k++) if (vue.etat(c.relative(t.nozzle(), k)).isAir()) interdites.add(c.relative(t.nozzle(), k).asLong());
	}

	static List<BlockPos> cellules(Vue vue, BlockPos principale) { return com.spacecraft.survival.SuitStation.stationCells(vue.etat(principale), principale); }

	private void borner(BlockPos p) {
		int[] v = {p.getX(), p.getY(), p.getZ()};
		for (int axe = 0; axe < 3; axe++) {
			long cle = ligne(v, axe), deja = lignes[axe].getOrDefault(cle, Long.MIN_VALUE);
			int min = v[axe], max = v[axe];
			if (deja != Long.MIN_VALUE) { min = Math.min(min, (int) (deja >> 32)); max = Math.max(max, (int) deja); }
			lignes[axe].put(cle, (long) min << 32 | max & 0xffffffffL);
		}
	}

	private static long ligne(int[] v, int axe) { return BlockPos.asLong(axe == 0 ? 0 : v[0], axe == 1 ? 0 : v[1], axe == 2 ? 0 : v[2]); }

	/** Dedans : au moins 4 des 6 directions butent sur quelque chose. Une pièce fermée donne toujours 6. */
	private boolean dedans(BlockPos p) {
		AirtightProfile moi = Airtightness.profile(vue.etat(p));
		int[] v = {p.getX(), p.getY(), p.getZ()};
		int n = 0;
		for (Direction d : DIRS) {
			if (moi.sealed(d) || moi.partialFace(d) != null) { n++; continue; }
			int axe = d.getAxis().ordinal();
			long b = lignes[axe].getOrDefault(ligne(v, axe), Long.MIN_VALUE);
			if (b != Long.MIN_VALUE && (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? (int) b > v[axe] : (int) (b >> 32) < v[axe])) n++;
		}
		return n >= 4;
	}

	/** Parcours depuis la sortie d'une bouche, avec des bouchons virtuels. Dehors : la coque (lignes), ou le ciel comme le jeu au sol. */
	final class Parcours {
		final long depart;
		final LongOpenHashSet bouchons;
		final LongOpenHashSet vues = new LongOpenHashSet();
		private final Long2LongOpenHashMap parents = new Long2LongOpenHashMap();
		private final LongArrayList file = new LongArrayList();
		private int tete;
		private final boolean parCiel;
		/** Sous un bouchon, le ciel ne se voit plus. */
		private final Long2LongOpenHashMap ombres = new Long2LongOpenHashMap();
		/** Première case dehors, et la dernière dedans. */
		boolean sorti, inconnu, departDehors;
		private long dehors, trou;

		Parcours(long depart, LongOpenHashSet bouchons, boolean parCiel) {
			this.depart = depart; this.bouchons = bouchons; this.parCiel = parCiel;
			vues.add(depart); file.add(depart);
			ombres.defaultReturnValue(Long.MIN_VALUE);
			if (parCiel) for (long b : bouchons) { long col = BlockPos.asLong(BlockPos.getX(b), 0, BlockPos.getZ(b)); ombres.put(col, Math.max(ombres.get(col), BlockPos.getY(b))); }
			departDehors = parCiel ? espace.probe(depart) != RoomSpace.UNKNOWN && ciel(depart, espace.exposed()) : !dedans(BlockPos.of(depart));
		}

		private boolean ciel(long c, boolean expose) { return expose && ombres.get(BlockPos.asLong(BlockPos.getX(c), 0, BlockPos.getZ(c))) < BlockPos.getY(c); }

		/** Une case ; faux quand le parcours est fini. */
		boolean pas() {
			if (departDehors || sorti || tete >= file.size() || vues.size() > 2 * PressureSettings.maxRoomCells) return false;
			long ici = file.getLong(tete++);
			if (espace.probe(ici) == RoomSpace.UNKNOWN) { inconnu = true; return true; }
			AirtightProfile moi = espace.profile();
			for (Direction d : DIRS) {
				if (moi.sealed(d)) continue;
				long suite = BlockPos.offset(ici, d);
				if (vues.contains(suite) || bouchons.contains(suite)) continue;
				if (espace.probe(suite) == RoomSpace.UNKNOWN) { inconnu = true; continue; }
				boolean expose = espace.exposed();
				if (Airtightness.passageClosed(moi, d, espace.profile())) continue;
				parents.put(suite, ici);
				if (parCiel ? ciel(suite, expose) : !dedans(BlockPos.of(suite))) { sorti = true; dehors = suite; trou = ici; return false; }
				vues.add(suite); file.add(suite);
			}
			return true;
		}

		boolean tropGrand() { return !sorti && vues.size() > PressureSettings.maxRoomCells; }
		long trou() { return trou; }
		long dehors() { return dehors; }

		/** De la bouche jusqu'à la sortie. */
		List<BlockPos> chemin() {
			List<BlockPos> l = new ArrayList<>();
			long c = dehors;
			l.add(BlockPos.of(c));
			while (c != depart) { c = parents.get(c); l.add(BlockPos.of(c)); }
			java.util.Collections.reverse(l);
			return l;
		}
	}

	int sorte(long c) {
		if (porte(c)) return PORTE;
		BlockPos p = BlockPos.of(c);
		BlockState etat = vue.etat(p);
		if (etat.isAir()) {
			if (interdites.contains(c)) return VOULU;
			for (Direction d : DIRS) {
				BlockState v = vue.etat(p.relative(d));
				if (v.is(ModBlocks.CONNECTOR)) return VOULU;
			}
			return VIDE;
		}
		if (!BuildStage.isComplete(etat)) return INACHEVE;
		String nom = BuiltInRegistries.BLOCK.getKey(etat.getBlock()).getPath();
		return nom.contains("armor") || nom.startsWith("window") ? FORME : PAS_ETANCHE;
	}

	/** Toute la brèche autour du trou trouvé : les cases de même sorte, dans le plan de la paroi, qui donnent dehors. */
	LongArrayList breche(long trou, long dehors) {
		BlockPos t = BlockPos.of(trou), h = BlockPos.of(dehors);
		Direction sens = Direction.getNearest(h.getX() - t.getX(), h.getY() - t.getY(), h.getZ() - t.getZ(), Direction.UP);
		int sorte = sorte(trou);
		LongArrayList l = new LongArrayList(); LongOpenHashSet vu = new LongOpenHashSet();
		l.add(trou); vu.add(trou);
		for (int i = 0; i < l.size() && l.size() <= TROUS_MAX; i++) {
			long c = l.getLong(i);
			for (Direction d : DIRS) {
				if (d.getAxis() == sens.getAxis()) continue;
				long n = BlockPos.offset(c, d);
				if (!vu.add(n) || sorte(n) != sorte) continue;
				BlockPos p = BlockPos.of(n);
				AirtightProfile moi = Airtightness.profile(vue.etat(p));
				if (!dedans(p) || dedans(p.relative(sens)) || Airtightness.passageClosed(moi, sens, Airtightness.profile(vue.etat(p.relative(sens))))) continue;
				l.add(n);
			}
		}
		return l;
	}
}
