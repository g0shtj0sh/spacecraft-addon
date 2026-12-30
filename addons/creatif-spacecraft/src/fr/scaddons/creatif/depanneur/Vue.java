package fr.scaddons.creatif.depanneur;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.Agent;
import com.spacecraft.logic.Construct;
import com.spacecraft.logic.TargetRights;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.storage.ShipSection;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Une grille en cours de vérification : la coque visée, une de ses pièces mobiles, un vaisseau amarré, ou une base au sol. Lecture seule. */
public final class Vue {
	/** Pourquoi un bloc ne travaille pas, avant toute raison propre à sa famille. Seule la famille citée en parle, les autres se taisent. */
	public enum Muet {
		/** Il devrait marcher. */ NON,
		/** Pas fini de souder (MACH en parle). */ INACHEVE,
		/** Abîmé (MACH en parle). */ ABIME,
		/** Éteint à la main (la famille du bloc en parle). */ ETEINT
	}
	public static final int CASES_MAX = 32_768;

	public final ServerPlayer joueur;
	public final ServerLevel niveau;
	public final GridContext ctx;
	public final @Nullable ShipEntity vaisseau;
	public final Construct construction;
	/** Case visée par le joueur ; une case de cette grille même si ce n'est pas la grille visée. */
	public final BlockPos visee;
	/** La grille visée par le joueur (une seule par vérification). */
	public final boolean principale;
	/** Machines de cette grille, photographiées au début. */
	public final List<SEBlockEntity> machines;
	private final Map<SEBlockEntity, Muet> muets = new IdentityHashMap<>();
	private final LongArrayList cases = new LongArrayList();
	private boolean coupee;
	private final TargetRights droits;
	/** Une partie de la base est à quelqu'un d'autre : pas lue. */
	public final boolean partielle;

	/** « Décollage » : une base est lue comme si elle était déjà assemblée. */
	public final boolean decollage;
	/** Ce qui volera : masse, inertie, sens du poste et hauteur. Rempli par la famille qui le mesure, pour « Décollage » seulement. */
	public record Corps(double masse, org.joml.Matrix3dc inertie, com.spacecraft.content.block.armor.shape.ShapeOrientation sens, double hauteur) {}
	public @Nullable Corps corps;
	/** Postes de pilotage où l'on peut s'asseoir, et ceux où la tête ne passe pas (relevés par la famille Machines). */
	public int postesLibres, postesGenes;

	Vue(ServerPlayer joueur, GridContext ctx, Construct construction, BlockPos visee, boolean principale, boolean decollage) {
		this.decollage = decollage;
		this.joueur = joueur; this.niveau = joueur.level(); this.ctx = ctx; this.construction = construction; this.visee = visee.immutable(); this.principale = principale;
		this.vaisseau = ctx.ship().orElse(null) instanceof ShipEntity s ? s : null;
		List<SEBlockEntity> l = new ArrayList<>();
		/* Des bases collées partagent une grille : celles des autres joueurs ne se lisent pas. À bord, le vaisseau entier est déjà permis. */
		droits = new TargetRights(new Agent.PlayerAgent(joueur), niveau);
		boolean autrui = false;
		for (SEBlockEntity be : ctx.grid().blockEntities()) if (!be.isRemoved()) {
			if (vaisseau != null || droits.mayOwn(ctx, be.placer(), be)) l.add(be); else autrui = true;
		}
		this.machines = List.copyOf(l); this.partielle = autrui;
	}

	/** Toujours là, et toujours la même grille (une base est reconstruite quand elle change). */
	public boolean valable() {
		if (vaisseau != null) return !vaisseau.isRemoved() && vaisseau.level() == joueur.level();
		return joueur.level() == niveau && (machines.isEmpty() || !machines.getFirst().isRemoved() && machines.getFirst().gridContext() != null);
	}
	public int grille() { return vaisseau == null ? -1 : vaisseau.getId(); }
	public BlockState etat(BlockPos pos) { return ctx.getBlockState(pos); }

	/** Toutes les cases bâties de la grille (armure comprise), prêtes avant la première étape des familles. */
	public LongList cases() { return cases; }
	/** Grille plus grande que {@value #CASES_MAX} cases, ou en partie à un autre joueur : ne rien conclure d'une absence. */
	public boolean coupee() { return coupee || partielle; }

	/** Le joueur a le droit de lire ce bloc. À demander avant de montrer un bloc qui ne vient pas de {@link #machines} (réseau partagé, vaisseau amarré). */
	public boolean lisible(SEBlockEntity be) { GridContext g = be.gridContext(); return g != null && droits.mayOwn(g, be.placer(), be); }

	public Muet muet(SEBlockEntity be) {
		return muets.computeIfAbsent(be, b -> {
			if (!b.isFunctional()) return com.spacecraft.grid.construction.BuildStage.of(b.getBlockState()) == com.spacecraft.grid.construction.BuildStage.DAMAGED ? Muet.ABIME : Muet.INACHEVE;
			return b.hasOnOff() && !b.isEnabled() ? Muet.ETEINT : Muet.NON;
		});
	}
	/** Machines d'une sorte, allumées ou non. */
	public <T> List<T> machines(Class<T> sorte) { return machines.stream().filter(sorte::isInstance).map(sorte::cast).toList(); }

	/** Relève les cases, coupé en petits pas. */
	Etape recenser() {
		if (vaisseau != null) {
			var it = new it.unimi.dsi.fastutil.longs.LongArrayList(vaisseau.getStorage().sectionKeys()).iterator();
			return Etape.tantQue(() -> {
				if (!it.hasNext()) return false;
				long cle = it.nextLong(); ShipSection s = vaisseau.getStorage().section(cle);
				if (s == null || s.isEmpty()) return true;
				int ox = SectionPos.sectionToBlockCoord(SectionPos.x(cle)), oy = SectionPos.sectionToBlockCoord(SectionPos.y(cle)), oz = SectionPos.sectionToBlockCoord(SectionPos.z(cle));
				for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) if (!s.get(x, y, z).isAir()) { if (cases.size() >= CASES_MAX) { coupee = true; return false; } cases.add(BlockPos.asLong(ox + x, oy + y, oz + z)); }
				return true;
			});
		}
		LongArrayFIFOQueue file = new LongArrayFIFOQueue(); LongOpenHashSet vues = new LongOpenHashSet();
		BlockPos depart = ctx.grid().contains(visee) || machines.isEmpty() ? visee : machines.getFirst().gridPos();
		if (ctx.grid().contains(depart)) { file.enqueue(depart.asLong()); vues.add(depart.asLong()); }
		BlockPos.MutableBlockPos v = new BlockPos.MutableBlockPos();
		return Etape.tantQue(() -> {
			if (file.isEmpty()) return false;
			if (cases.size() >= CASES_MAX) { coupee = true; return false; }
			long p = file.dequeueLong(); cases.add(p);
			for (Direction d : Direction.values()) { v.set(p).move(d); long q = v.asLong(); if (!vues.contains(q) && ctx.grid().contains(v)) { vues.add(q); file.enqueue(q); } }
			return true;
		});
	}
}
