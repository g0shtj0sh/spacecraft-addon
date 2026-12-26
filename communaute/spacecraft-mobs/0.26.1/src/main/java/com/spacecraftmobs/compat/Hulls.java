package com.spacecraftmobs.compat;

import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.VanillaBlockDamage;
import com.spacecraft.combat.WeaponBlasts;
import com.spacecraft.combat.WeaponRules;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.projectile.ShipBlockHitResult;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.attach.AttachFrames;
import com.spacecraft.ship.attach.ServerShipAttachments;
import com.spacecraft.ship.interact.ShipBlockGetter;
import com.mojang.serialization.Codec;
import com.spacecraft.space.EntityGravity;
import com.spacecraft.space.SpaceRules;
import com.spacecraft.space.orbit.ShipTransfer;
import com.spacecraftmobs.HullDweller;
import com.spacecraftmobs.SpaceCraftMobs;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Seul endroit, côté serveur, qui parle au code de SpaceCraft : à relire à chaque nouvelle version du mod.
 * Le reste de l'addon ne connaît qu'un {@link Spot} : une coque (vaisseau, ou blocs posés dans le monde), un de ses blocs et la face libre visée.
 */
public final class Hulls {
	/** Où sont les blocs : sur un vaisseau, ou dans le monde ({@code ship} nul) quand rien n'est assemblé. */
	public record Hull(Level level, @Nullable ShipEntity ship) {
		public boolean alive() {
			return this.ship == null || Hulls.alive(this.ship);
		}

		public boolean same(Hull other) {
			return this.ship == other.ship && this.level == other.level;
		}

		/** Chunk pas chargé : ni vide ni mangeable, et surtout pas chargé pour autant. */
		public BlockState state(BlockPos pos) {
			return this.ship != null ? this.ship.getBlockState(pos) : this.level.isLoaded(pos) ? this.level.getBlockState(pos) : Blocks.BEDROCK.defaultBlockState();
		}

		/** De la place pour s'accrocher ? Dans le monde, l'herbe ou la neige ne gênent pas. */
		public boolean open(BlockPos pos) {
			BlockState state = state(pos);
			return state.isAir() || this.ship == null && state.canBeReplaced() && state.getFluidState().isEmpty();
		}

		/** Dans le monde, seuls les blocs de SpaceCraft se mangent, pas le terrain. */
		public boolean edible(BlockPos pos) {
			return this.ship != null ? Hulls.edible(this.ship, pos) : maxIntegrity(state(pos)) > 0;
		}

		public Vec3 toWorld(Vec3 local) {
			return this.ship != null ? this.ship.getTransform().toWorld(local) : local;
		}

		public Vec3 toLocal(Vec3 world) {
			return this.ship != null ? this.ship.getTransform().toLocal(world) : world;
		}
	}

	/** Face libre d'un bloc de coque, en coordonnées de la coque. */
	public record Spot(Hull hull, BlockPos block, Direction face) {
		public Spot(ShipEntity ship, BlockPos block, Direction face) {
			this(new Hull(ship.level(), ship), block, face);
		}

		/** Null si le bloc est dans le monde. */
		public @Nullable ShipEntity ship() {
			return this.hull.ship();
		}

		public Vec3 local() {
			return contact(this.block, this.face);
		}

		/** Point de contact dans le monde. */
		public Vec3 world() {
			return this.hull.toWorld(local());
		}

		/** Direction qui s'éloigne de la coque, dans le monde. */
		public Vec3 normal() {
			return ship() != null ? ship().getTransform().toWorldDir(this.face.getUnitVec3()) : this.face.getUnitVec3();
		}

		/** Vitesse du point de contact, en blocs par tick. */
		public Vec3 velocity() {
			return ship() != null ? AttachFrames.pointVelocityPerTick(ship(), ship().getTransform(), world()) : Vec3.ZERO;
		}

		public BlockState state() {
			return this.hull.state(this.block);
		}

		public boolean usable() {
			return this.hull.alive() && this.hull.edible(this.block) && this.hull.open(this.block.relative(this.face));
		}
	}

	/** {@code later} : bloc Minecraft, le résultat n'est connu qu'au tick suivant. */
	public record Bite(boolean allowed, boolean destroyed, boolean later) {}

	private Hulls() {}

	public static Vec3 contact(BlockPos block, Direction face) {
		return Vec3.atCenterOf(block).add(face.getUnitVec3().scale(0.5));
	}

	public static boolean alive(@Nullable ShipEntity ship) {
		return ship != null && !ship.isRemoved() && !ship.isUnreadable();
	}

	public static @Nullable ShipEntity ship(Level level, int entityId) {
		return entityId >= 0 && level.getEntity(entityId) instanceof ShipEntity ship && alive(ship) ? ship : null;
	}

	public static @Nullable ShipEntity ship(ServerLevel level, UUID uuid) {
		return level.getEntity(uuid) instanceof ShipEntity ship && alive(ship) ? ship : null;
	}

	/** PV d'un bloc du mod, 0 pour un bloc Minecraft. */
	public static float maxIntegrity(BlockState state) {
		ConstructionDefinition definition = ConstructionDefinitions.get(state);
		return definition == null ? 0 : definition.maxIntegrity();
	}

	public static boolean edible(ShipEntity ship, BlockPos block) {
		BlockState state = ship.getBlockState(block);
		return !state.isAir() && (maxIntegrity(state) > 0 || !VanillaBlockDamage.immune(state, new ShipBlockGetter(ship.getStorage()), block));
	}

	/** Coque la plus proche, visée depuis {@code from} : la première face extérieure sur la ligne vers le vaisseau. */
	public static @Nullable Spot find(ServerLevel level, Vec3 from, double range, Predicate<ShipEntity> room, Predicate<Spot> free) {
		ShipEntity ship = nearest(level, from, range, room);

		if (ship == null)
			return null;

		AABB box = ship.getWorldBounds();
		// D'abord droit sur la partie la plus proche, puis vers le centre.
		Vec3 near = new Vec3(Math.clamp(from.x, box.minX, box.maxX), Math.clamp(from.y, box.minY, box.maxY), Math.clamp(from.z, box.minZ, box.maxZ));

		for (Vec3 aim : new Vec3[] {near.lerp(box.getCenter(), 0.25), box.getCenter(), ship.position()}) {
			var hit = ShipManager.get(level).raycast(from, aim.add(aim.subtract(from).normalize().scale(4)), other -> other != ship).orElse(null);

			if (hit != null) {
				Spot spot = around(new Hull(level, ship), hit.localLocation(), 2, free);

				if (spot != null)
					return spot;
			}
		}

		return null;
	}

	/** Sections de chunk fouillées au plus par recherche. */
	private static final int SECTIONS = 32;

	private record Part(LevelChunk chunk, int index, BlockPos corner, double distance) {}

	/** Bloc de SpaceCraft posé dans le monde, sans vaisseau, le plus proche de {@code from}. Ne lit que les chunks chargés. */
	public static @Nullable Spot findPlaced(ServerLevel level, Vec3 from, double range, Predicate<Spot> wanted) {
		List<Part> parts = new ArrayList<>();
		double bestDistance = range * range;

		for (int x = Mth.floor(from.x - range) >> 4; x <= Mth.floor(from.x + range) >> 4; x++)
			for (int z = Mth.floor(from.z - range) >> 4; z <= Mth.floor(from.z + range) >> 4; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);

				if (chunk == null)
					continue;

				LevelChunkSection[] sections = chunk.getSections();

				for (int i = 0; i < sections.length; i++) {
					BlockPos corner = new BlockPos(x << 4, level.getSectionYFromSectionIndex(i) << 4, z << 4);
					double distance = new AABB(corner).expandTowards(15, 15, 15).distanceToSqr(from);

					if (distance < bestDistance && !sections[i].hasOnlyAir() && sections[i].maybeHas(state -> maxIntegrity(state) > 0))
						parts.add(new Part(chunk, i, corner, distance));
				}
			}

		parts.sort(Comparator.comparingDouble(Part::distance));
		Hull hull = new Hull(level, null);
		Spot best = null;
		int searched = 0;

		for (Part part : parts) {
			if (part.distance() >= bestDistance || searched++ >= SECTIONS)
				break;

			LevelChunkSection section = part.chunk().getSection(part.index());

			for (int i = 0; i < 4096; i++) {
				BlockState state = section.getBlockState(i & 15, i >> 8, i >> 4 & 15);

				if (state.isAir() || maxIntegrity(state) <= 0)
					continue;

				BlockPos pos = part.corner().offset(i & 15, i >> 8, i >> 4 & 15);

				for (Direction face : Direction.values()) {
					double distance = contact(pos, face).distanceToSqr(from);

					if (distance >= bestDistance || !hull.open(pos.relative(face)))
						continue;

					Spot spot = new Spot(hull, pos, face);

					if (wanted.test(spot)) {
						best = spot;
						bestDistance = distance;
					}
				}
			}
		}

		return best;
	}

	/** Face mangeable la plus proche d'un point de la coque, à {@code radius} blocs au plus. */
	public static @Nullable Spot around(Hull hull, Vec3 local, int radius, Predicate<Spot> free) {
		BlockPos center = BlockPos.containing(local);
		Spot best = null;
		double bestDistance = Double.MAX_VALUE;

		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
			if (!hull.edible(pos))
				continue;

			for (Direction face : Direction.values()) {
				double distance = contact(pos, face).distanceToSqr(local);

				if (distance >= bestDistance || !hull.open(pos.relative(face)))
					continue;

				Spot spot = new Spot(hull, pos.immutable(), face);

				if (free.test(spot)) {
					best = spot;
					bestDistance = distance;
				}
			}
		}

		return best;
	}

	/** Les deux cases appartiennent-elles au même bloc (cockpit, réacteur… sur plusieurs cases) ? */
	public static boolean sameBlock(Hull hull, BlockPos a, BlockPos b) {
		return a.equals(b) || owner(hull, a).equals(owner(hull, b));
	}

	private static BlockPos owner(Hull hull, BlockPos pos) {
		BlockState state = hull.state(pos);
		return state.getBlock() instanceof MultiCellBlock ? MultiCellBlock.owner(pos, state, hull::state) : pos;
	}

	/** Créatures accrochées à ce vaisseau. */
	public static <T extends HullDweller> List<T> dwellers(ShipEntity ship, Class<T> type, Predicate<T> filter) {
		return ship.level().getEntitiesOfClass(type, ship.getWorldBounds().inflate(3),
				mob -> mob.isAlive() && mob.spot() != null && mob.spot().ship() == ship && filter.test(mob));
	}

	/** Dans le monde, une coque n'a pas de bords : on compte les créatures à cette distance. */
	private static final double CROWD = 24;

	/** Créatures accrochées à la même coque que {@code spot}, ou tout près si elle est posée dans le monde. */
	public static <T extends HullDweller> List<T> neighbours(Spot spot, Class<T> type, Predicate<T> filter) {
		return spot.ship() != null ? dwellers(spot.ship(), type, filter) : spot.hull().level().getEntitiesOfClass(type, AABB.ofSize(spot.world(), 2 * CROWD, 2 * CROWD, 2 * CROWD),
				mob -> mob.isAlive() && mob.spot() != null && mob.spot().ship() == null && filter.test(mob));
	}

	/** Place d'une ponte, à 8 blocs au plus : une fois sur deux à l'intérieur du vaisseau s'il y a une pièce, sinon dehors. */
	public static @Nullable Spot nest(Hull hull, Vec3 local, RandomSource random, Predicate<Spot> free) {
		BlockPos center = BlockPos.containing(local);
		Spot inside = null, outside = null;

		for (int i = 0; i < 1500 && (inside == null || outside == null); i++) {
			BlockPos pos = center.offset(random.nextInt(17) - 8, random.nextInt(17) - 8, random.nextInt(17) - 8);

			if (!hull.edible(pos))
				continue;

			Direction face = Direction.getRandom(random);
			BlockPos air = pos.relative(face);

			if (!hull.open(air))
				continue;

			boolean sheltered = hull.ship() != null ? sheltered(hull.ship(), air) : enclosed(hull, air);
			Spot spot = new Spot(hull, pos, face);

			if ((sheltered ? inside : outside) == null && free.test(spot)) {
				if (sheltered)
					inside = spot;
				else
					outside = spot;
			}
		}

		return inside == null || outside != null && random.nextBoolean() ? outside : inside;
	}

	private record Node(BlockPos block, Direction face) {}

	/**
	 * Chemin le long de la surface vers le bloc qui rapporte le plus ({@code worth}), le plus proche à valeur égale ;
	 * vide si celui d'où il part est déjà le meilleur. Les blocs déjà pris sont contournés.
	 */
	public static Deque<Spot> route(Spot start, HullDweller seeker, ToIntFunction<BlockState> worth) {
		Hull hull = start.hull();
		ShipEntity ship = hull.ship();
		Set<BlockPos> taken = new HashSet<>();

		for (HullDweller other : neighbours(start, HullDweller.class, mob -> mob != seeker))
			taken.add(owner(hull, other.heldBlock()));

		// Un bloc protégé par un inhibiteur ne vaut rien : il va manger plus loin s'il peut.
		if (ship != null && Inhibitors.guards(ship))
			return new ArrayDeque<>();

		List<Inhibitors.Zone> zones = Inhibitors.zones((ServerLevel)hull.level(), ship != null ? ship.getWorldBounds() : AABB.ofSize(start.world(), 1024, 1024, 1024));
		ToIntFunction<BlockPos> value = pos -> !zones.isEmpty() && Inhibitors.covers(zones, hull.toWorld(Vec3.atCenterOf(pos))) ? -1 : worth.applyAsInt(hull.state(pos));
		Map<Node, Node> from = new HashMap<>();
		Deque<Node> queue = new ArrayDeque<>();
		Node first = new Node(start.block(), start.face()), best = first;
		int bestWorth = value.applyAsInt(start.block());
		from.put(first, first);
		queue.add(first);

		while (!queue.isEmpty() && from.size() < 2500) {
			Node node = queue.poll();
			int found = value.applyAsInt(node.block());

			if (found > bestWorth) {
				best = node;
				bestWorth = found;
			}

			BlockPos above = node.block().relative(node.face());

			for (Direction side : Direction.values()) {
				if (side.getAxis() == node.face().getAxis())
					continue;

				// Angle rentrant, bloc voisin, ou arête à contourner.
				Node next = !hull.open(above.relative(side)) ? new Node(above.relative(side), side.getOpposite())
						: !hull.open(node.block().relative(side)) ? new Node(node.block().relative(side), node.face())
						: new Node(node.block(), side);

				if (!from.containsKey(next) && hull.edible(next.block()) && !taken.contains(owner(hull, next.block()))) {
					from.put(next, node);
					queue.add(next);
				}
			}
		}

		Deque<Spot> path = new ArrayDeque<>();

		for (Node node = best; !node.equals(first); node = from.get(node))
			path.addFirst(new Spot(hull, node.block(), node.face()));

		return path;
	}

	/** Vaisseau le plus proche qui a de la place. */
	public static @Nullable ShipEntity nearest(ServerLevel level, Vec3 from, double range, Predicate<ShipEntity> room) {
		return ShipManager.get(level).ships().stream()
				.filter(other -> alive(other) && other.getWorldBounds().distanceToSqr(from) < range * range && room.test(other))
				.min(Comparator.comparingDouble(other -> other.getWorldBounds().distanceToSqr(from))).orElse(null);
	}

	/** Vaisseau à chasser : le plus proche, en gardant de préférence celui déjà visé, les débris de quelques blocs en dernier. */
	public static @Nullable ShipEntity quarry(ServerLevel level, Vec3 from, double range, @Nullable ShipEntity current) {
		return ShipManager.get(level).ships().stream()
				.filter(other -> alive(other) && other.getWorldBounds().distanceToSqr(from) < range * range)
				.min(Comparator.comparingDouble(other -> (Math.sqrt(other.getWorldBounds().distanceToSqr(from)) + 20) * (other == current ? 0.6 : 1) * (other.getStorage().blockCount() < 12 ? 6 : 1)))
				.orElse(null);
	}

	/** Dans l'espace (apesanteur) plutôt que sur une planète ? */
	public static boolean inSpace(Level level) {
		return SpaceRules.isSpaceLike(level);
	}

	// --- À bord -----------------------------------------------------------------------------------------

	/** Vaisseau où se trouve ce joueur, debout ou assis ; null s'il est ailleurs. */
	private static @Nullable ShipEntity carrier(ServerPlayer player) {
		ShipEntity ship = ServerShipAttachments.shipOf(player);

		if (alive(ship))
			return ship;

		for (ShipEntity other : ShipManager.get(player.level()).intersecting(player.getBoundingBox().inflate(2)))
			if (alive(other) && other.seats().seatOf(player.getId()) != null)
				return other;

		return null;
	}

	public static boolean aboard(ServerPlayer player) {
		return carrier(player) != null;
	}

	/** Élan que son vaisseau donne à ce joueur, en blocs par tick ; nul s'il n'est pas à bord. */
	public static Vec3 momentum(ServerPlayer player) {
		ShipEntity ship = carrier(player);
		return ship == null ? Vec3.ZERO : AttachFrames.pointVelocityPerTick(ship, ship.getTransform(), player.position());
	}

	/** Vitesse de son vaisseau, en blocs par tick. */
	public static double aboardSpeed(ServerPlayer player) {
		ShipEntity ship = carrier(player);
		return ship == null ? 0 : velocity(ship).length();
	}

	/** Aucun bloc du monde (astéroïde) entre deux points. */
	public static boolean openSpace(Level level, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS;
	}

	/** Aucun bloc de vaisseau opaque entre deux points : les vitres laissent passer le regard. Marche aussi côté client. */
	public static boolean seesOut(Level level, Vec3 from, Vec3 to) {
		for (ShipEntity ship : ShipManager.get(level).ships())
			if (alive(ship) && ShipRaycast.clip(ship, from, to, BlockState::canOcclude) != null)
				return false;

		return true;
	}

	public static boolean anyShip(ServerLevel level, AABB box) {
		return ShipManager.get(level).anyIntersecting(box);
	}

	// --- Sol --------------------------------------------------------------------------------------------

	/** Face d'un bloc du monde (terrain ou astéroïde). */
	public record Ground(BlockPos block, Direction face) {}

	/** En dessous de cette part de sa plus grande taille connue, un vaisseau est « trop endommagé ». */
	private static final double WRECK = 0.6;
	/** Distance du sol : vaisseau proche du sol, et recherche plus large pour un vaisseau trop endommagé. */
	private static final int NEAR = 8, FAR = 48;
	/** Plus grand nombre de blocs vu sur ce vaisseau par un mangeur, gardé avec lui. */
	private static final AttachmentType<Integer> PEAK = AttachmentRegistry.createPersistent(SpaceCraftMobs.id("taille_max"), Codec.INT);

	/** À appeler tant qu'un mangeur est à bord : note la taille du vaisseau avant qu'il soit rongé. */
	public static void remember(ShipEntity ship) {
		int blocks = ship.getStorage().blockCount();

		if (blocks > ship.getAttachedOrElse(PEAK, 0))
			ship.setAttached(PEAK, blocks);
	}

	/** A-t-il perdu 40 % de ses blocs ou plus ? */
	public static boolean wrecked(ShipEntity ship) {
		return ship.getStorage().blockCount() <= WRECK * ship.getAttachedOrElse(PEAK, 0);
	}

	/** Place au sol près de la coque, si elle en est proche ou trop endommagée ; dans l'espace, le sol est celui des astéroïdes. */
	public static @Nullable Ground ground(ServerLevel level, Spot spot, RandomSource random, Predicate<Ground> free) {
		AABB box = spot.ship() != null ? spot.ship().getWorldBounds() : AABB.ofSize(spot.world(), 10, 6, 10);
		boolean space = SpaceRules.isSpaceLike(level);
		int reach = spot.ship() != null && wrecked(spot.ship()) ? FAR : NEAR;

		for (int i = 0; i < 80; i++) {
			Vec3 from = new Vec3(Mth.lerp(random.nextDouble(), box.minX - 4, box.maxX + 4), space ? Mth.lerp(random.nextDouble(), box.minY - 2, box.maxY + 2) : box.minY + 1.5,
					Mth.lerp(random.nextDouble(), box.minZ - 4, box.maxZ + 4));
			Vec3 way = space ? new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize() : new Vec3(0, -1, 0);
			Vec3 to = from.add(way.scale(reach + 1.5));

			if (!level.hasChunkAt(BlockPos.containing(from)) || !level.hasChunkAt(BlockPos.containing(to)))
				continue;

			BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));

			if (hit.getType() != HitResult.Type.BLOCK || hit.isInside())
				continue;

			Ground ground = new Ground(hit.getBlockPos().immutable(), hit.getDirection());

			if (holds(level, ground) && !ShipManager.get(level).anyIntersecting(AABB.ofSize(contact(ground.block(), ground.face()).add(ground.face().getUnitVec3().scale(0.4)), 0.6, 0.6, 0.6))
					&& free.test(ground))
				return ground;
		}

		return null;
	}

	/** Surface touchée : un bloc de vaisseau ({@code spot}) ou du monde ({@code ground}), et le point d'impact. */
	public record Surface(@Nullable Spot spot, @Nullable Ground ground, Vec3 point) {
		/** Direction qui s'éloigne de la surface, dans le monde. */
		public Vec3 normal() {
			return this.spot != null ? this.spot.normal() : this.ground.face().getUnitVec3();
		}
	}

	/** Surface touchée par un projectile : le mod rend un impact spécial quand c'est un vaisseau. */
	public static Surface surface(BlockHitResult hit) {
		return hit instanceof ShipBlockHitResult ship ? new Surface(new Spot(ship.ship(), ship.localPos().immutable(), ship.localFace()), null, hit.getLocation())
				: new Surface(null, new Ground(hit.getBlockPos().immutable(), hit.getDirection()), hit.getLocation());
	}

	/** Première surface, monde ou vaisseau, entre deux points. */
	public static @Nullable Surface between(ServerLevel level, Vec3 from, Vec3 to) {
		BlockHitResult world = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
		boolean found = world.getType() == HitResult.Type.BLOCK;
		var ship = ShipManager.get(level).raycast(from, to).orElse(null);

		if (ship != null && alive(ship.ship()) && (!found || ship.location().distanceToSqr(from) < world.getLocation().distanceToSqr(from)))
			return new Surface(new Spot(ship.ship(), ship.localPos().immutable(), ship.face()), null, ship.location());

		return found && !world.isInside() ? surface(world) : null;
	}

	/** Forme d'un bloc, sur le vaisseau ou dans le monde. */
	public static boolean solid(ServerLevel level, @Nullable ShipEntity ship, BlockPos pos) {
		return ship != null ? !ship.getBlockState(pos).isAir() : !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/** Bloc solide avec de l'air devant : une ponte peut y tenir. */
	public static boolean holds(ServerLevel level, Ground ground) {
		return level.getBlockState(ground.block()).isFaceSturdy(level, ground.block(), ground.face()) && level.getBlockState(ground.block().relative(ground.face())).isAir();
	}

	/** Gravité ressentie, en blocs par tick² (0 dans l'espace). */
	public static double gravity(Entity entity) {
		return 0.04 * EntityGravity.factor(entity);
	}

	/** Case à l'abri : un bloc du vaisseau dans chacune des six directions. */
	public static boolean sheltered(ShipEntity ship, BlockPos air) {
		BoundingBox box = ship.getStorage().bounds();

		if (box == null)
			return false;

		for (Direction direction : Direction.values()) {
			BlockPos.MutableBlockPos pos = air.mutable();

			do {
				if (!box.isInside(pos))
					return false;
			}
			while (ship.getBlockState(pos.move(direction)).isAir());
		}

		return true;
	}

	/** Même test dans le monde, sans bords connus : 16 blocs au plus dans chaque direction. */
	private static boolean enclosed(Hull hull, BlockPos air) {
		for (Direction direction : Direction.values()) {
			int steps = 1;

			while (steps <= 16 && hull.open(air.relative(direction, steps)))
				steps++;

			if (steps > 16)
				return false;
		}

		return true;
	}

	/** Même recherche autour d'un point du monde, sur tous les vaisseaux qui le touchent (coque coupée en deux, fusion…), puis sur les blocs posés si {@code placed}. */
	public static @Nullable Spot aroundWorld(ServerLevel level, Vec3 world, int radius, boolean placed, Predicate<Spot> free) {
		for (ShipEntity ship : List.copyOf(ShipManager.get(level).intersecting(AABB.ofSize(world, 3, 3, 3)))) {
			Spot spot = alive(ship) ? around(new Hull(level, ship), ship.getTransform().toLocal(world), radius, free) : null;

			if (spot != null)
				return spot;
		}

		return placed ? around(new Hull(level, null), world, radius, free) : null;
	}

	/** Les protections du serveur (point d'apparition, zones protégées) laissent-elles la nature casser ici ? */
	public static boolean mayBreak(ServerLevel level, Vec3 at) {
		return Shooter.natural(level).mayBreakAt(level, BlockPos.containing(at));
	}

	/** Résultat d'un coup de gueule : vaisseaux touchés et blocs détruits. */
	public record Crush(int hit, int destroyed) {}

	/**
	 * Coup de gueule en zone : {@code points} de dégâts à chaque bloc de vaisseau de la boule, {@code max} blocs au plus, du plus proche au plus loin.
	 * Un bloc de plusieurs cases ne compte qu'une fois.
	 */
	public static Crush crush(ServerLevel level, Vec3 center, double radius, float points, int max) {
		int hit = 0, destroyed = 0;

		for (ShipEntity ship : List.copyOf(ShipManager.get(level).intersecting(AABB.ofSize(center, 2 * radius, 2 * radius, 2 * radius)))) {
			if (!alive(ship))
				continue;

			Vec3 local = ship.getTransform().toLocal(center);
			BoundingBox box = ship.getStorage().bounds();

			if (box == null)
				continue;

			Set<BlockPos> targets = new HashSet<>();

			for (int x = Math.max(box.minX(), Mth.floor(local.x - radius)); x <= Math.min(box.maxX(), Mth.floor(local.x + radius)); x++)
				for (int y = Math.max(box.minY(), Mth.floor(local.y - radius)); y <= Math.min(box.maxY(), Mth.floor(local.y + radius)); y++)
					for (int z = Math.max(box.minZ(), Mth.floor(local.z - radius)); z <= Math.min(box.maxZ(), Mth.floor(local.z + radius)); z++) {
						BlockPos pos = new BlockPos(x, y, z);

						if (local.distanceToSqr(Vec3.atCenterOf(pos)) <= radius * radius && !ship.getBlockState(pos).isAir())
							targets.add(owner(new Hull(level, ship), pos).immutable());
					}

			List<BlockPos> order = new ArrayList<>(targets);
			order.sort(Comparator.comparingDouble(pos -> local.distanceToSqr(Vec3.atCenterOf(pos))));

			List<Inhibitors.Zone> zones = Inhibitors.zones(level, AABB.ofSize(center, 2 * radius, 2 * radius, 2 * radius));

			for (BlockPos pos : order) {
				// La coque a pu se couper en deux pendant les dégâts.
				if (hit >= max || !alive(ship))
					break;

				if (!edible(ship, pos) || Inhibitors.covers(zones, ship.getTransform().toWorld(Vec3.atCenterOf(pos))))
					continue;

				Bite bite = bite(level, new Spot(ship, pos, Direction.UP), points);

				if (bite.allowed())
					hit++;

				if (bite.destroyed() || bite.later())
					destroyed++;
			}
		}

		return new Crush(hit, destroyed);
	}

	/** Bloc du vaisseau le plus proche d'un point du monde ; null s'il n'en reste aucun. */
	public static @Nullable BlockPos closest(ShipEntity ship, Vec3 world) {
		Vec3 local = ship.getTransform().toLocal(world);
		BlockPos.MutableBlockPos best = new BlockPos.MutableBlockPos();
		double[] distance = {Double.MAX_VALUE};

		ship.getStorage().forEachBlock((x, y, z, state) -> {
			double dx = x + 0.5 - local.x, dy = y + 0.5 - local.y, dz = z + 0.5 - local.z, d = dx * dx + dy * dy + dz * dz;

			if (d < distance[0]) {
				distance[0] = d;
				best.set(x, y, z);
			}
		});

		return distance[0] == Double.MAX_VALUE ? null : best.immutable();
	}

	/** Vitesse d'un vaisseau en son centre, en blocs par tick. */
	public static Vec3 velocity(ShipEntity ship) {
		return AttachFrames.pointVelocityPerTick(ship, ship.getTransform(), ship.getWorldBounds().getCenter());
	}

	/** Une morsure : suit toutes les règles du mod (serveur, zones protégées, réservoirs qui explosent, coque coupée en deux). */
	public static Bite bite(ServerLevel level, Spot spot, float points) {
		Shooter shooter = Shooter.natural(level);
		ShipEntity ship = spot.ship();
		BlockState state = spot.state();

		// Dernier verrou : quel que soit le mangeur et par où qu'il vienne, un bloc protégé ne perd rien.
		if (Inhibitors.protects(level, spot.hull(), spot.block()))
			return new Bite(false, false, false);

		if (ship == null) {
			var grid = StaticGridManager.get(level).contextAt(spot.block());

			if (maxIntegrity(state) <= 0 || !WeaponRules.mayDamageWorldBlock(level, shooter, spot.block(), grid.grid()))
				return new Bite(false, false, false);

			var result = WeaponBlasts.damage(level, grid, spot.block(), points, 0, shooter, null);
			return new Bite(result != null, result != null && result.destroyed(), false);
		}

		if (maxIntegrity(state) > 0) {
			if (!WeaponRules.mayDamageShipBlock(level, shooter, ship, spot.block()) || ship.gridContext() == null)
				return new Bite(false, false, false);

			// Rien n'est récupéré : le bloc est mangé.
			var result = WeaponBlasts.damage(level, ship.gridContext(), spot.block(), points, 0, shooter, null);
			return new Bite(result != null, result != null && result.destroyed(), false);
		}

		if (!WeaponRules.mayDamageVanillaShipBlock(level, shooter, ship, spot.block()))
			return new Bite(false, false, false);

		VanillaBlockDamage.damageShip(level, ship, spot.block(), state, points, shooter, false);
		return new Bite(true, false, true);
	}

	/** Les mangeurs accrochés changent de dimension avec leur vaisseau. */
	public static void initialize() {
		ShipTransfer.registerParticipant(new Transit());
	}

	private record Rider(HullDweller mob, BlockPos block, Direction face, int peak) {}

	private static final class Transit implements ShipTransfer.TransitParticipant<List<Rider>> {
		@Override
		public @Nullable List<Rider> snapshot(ShipEntity ship) {
			List<Rider> riders = new ArrayList<>();

			for (HullDweller mob : ship.level().getEntitiesOfClass(HullDweller.class, ship.getWorldBounds().inflate(3), HullDweller::isAlive)) {
				Spot spot = mob.spot();

				if (spot != null && spot.ship() == ship)
					riders.add(new Rider(mob, spot.block(), spot.face(), ship.getAttachedOrElse(PEAK, 0)));
			}

			return riders.isEmpty() ? null : riders;
		}

		@Override
		public void restore(ShipEntity ship, List<Rider> riders) {
			ship.setAttached(PEAK, riders.getFirst().peak());

			for (Rider rider : riders) {
				if (rider.mob().isAlive() && !rider.mob().isRemoved())
					rider.mob().followShip((ServerLevel)ship.level(), new Spot(ship, rider.block(), rider.face()));
			}
		}

		@Override
		public void rollback(ShipEntity ship, List<Rider> riders) {
			for (Rider rider : riders)
				rider.mob().attach(new Spot(ship, rider.block(), rider.face()));
		}
	}
}
