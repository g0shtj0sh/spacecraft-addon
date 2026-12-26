package com.spacecraftmobs.compat;

import com.spacecraft.space.Asteroid;
import com.spacecraft.space.AsteroidChunkGenerator;
import com.spacecraft.space.AsteroidField;
import com.spacecraft.space.AsteroidKind;
import com.spacecraft.space.AsteroidMaterial;
import com.spacecraftmobs.MobKind;
import com.spacecraftmobs.Olivine;
import com.spacecraftmobs.Pallastre;
import com.spacecraftmobs.SpaceCraftMobs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Astéroïdes à olivine : rares, avec trois affleurements d'amas de cristaux bien visibles, chacun gardé par un Pallastre.
 * Tout se déduit de la graine et de l'astéroïde : chaque chunk retrouve seul sa part, sans rien lire chez ses voisins.
 */
public final class Nests {
	/** Part des astéroïdes rocheux assez gros qui portent de l'olivine. */
	private static final double CHANCE = 0.05;
	private static final double MIN_RADIUS = 10;
	public static final int PER_ASTEROID = 3;
	/** Portée d'un affleurement autour de son centre, en blocs. */
	public static final int REACH = 4;

	/** Amas de cristaux : sa case, et le côté vers lequel il pousse. */
	public record Crystal(BlockPos pos, Direction facing) {}

	/** Affleurement : bloc de surface au milieu, amas de cristaux, et place du Pallastre (coin bas centré) juste au-dessus. */
	public record Nest(BlockPos surface, List<Crystal> crystals, Vec3 guard) {}

	private Nests() {
	}

	private static long key(long seed, Asteroid asteroid) {
		return Mth.getSeed(Mth.floor(asteroid.centerX() * 16), Mth.floor(asteroid.centerY() * 16), Mth.floor(asteroid.centerZ() * 16)) ^ seed * 0x9E3779B97F4A7C15L;
	}

	private static double unit(long key, int x, int y, int z) {
		long h = (key ^ x * 0x632BE59BD9B4E019L ^ y * 0x2545F4914F6CDD1DL ^ z * 0x5DEECE66DL) * 0xFF51AFD7ED558CCDL;
		h = (h ^ h >>> 33) * 0xC4CEB9FE1A85EC53L;
		return ((h ^ h >>> 33) >>> 11) * 0x1.0p-53;
	}

	/** Les trois affleurements de cet astéroïde, ou une liste vide s'il ne porte pas d'olivine. */
	public static List<Nest> of(long seed, AsteroidField field, Asteroid asteroid) {
		if (asteroid.kind() == AsteroidKind.ICE || asteroid.radius() < MIN_RADIUS)
			return List.of();

		long key = key(seed, asteroid);
		RandomSource random = RandomSource.create(key);

		// Ceux du départ n'en ont pas : on y arrive sans arme.
		if (random.nextDouble() >= CHANCE || field.startAsteroids().contains(asteroid))
			return List.of();

		List<Nest> nests = new ArrayList<>();
		List<Vec3> ways = new ArrayList<>();

		for (int attempt = 0; attempt < 80 && nests.size() < PER_ASTEROID; attempt++) {
			Vec3 way = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
			// Bien répartis autour de l'astéroïde : il y en a toujours un de visible.
			if (ways.stream().anyMatch(other -> other.dot(way) > 0.2))
				continue;

			Nest nest = settle(key, asteroid, way);

			if (nest != null) {
				nests.add(nest);
				ways.add(way);
			}
		}

		return nests.size() == PER_ASTEROID ? nests : List.of();
	}

	private static @Nullable Nest settle(long key, Asteroid asteroid, Vec3 way) {
		Vec3 center = new Vec3(asteroid.centerX(), asteroid.centerY(), asteroid.centerZ());
		double far = new Vec3(asteroid.maxX() - asteroid.minX(), asteroid.maxY() - asteroid.minY(), asteroid.maxZ() - asteroid.minZ()).length() / 2 + 2;
		double at = far;

		while (at > 0 && !solid(asteroid, BlockPos.containing(center.add(way.scale(at)))))
			at -= 0.5;

		if (at <= 0)
			return null;

		BlockPos surface = BlockPos.containing(center.add(way.scale(at)));
		List<Crystal> spots = new ArrayList<>(), crystals = new ArrayList<>();

		for (BlockPos pos : BlockPos.betweenClosed(surface.offset(-REACH, -REACH, -REACH), surface.offset(REACH, REACH, REACH))) {
			if (solid(asteroid, pos) || pos.distSqr(surface) > REACH * REACH)
				continue;

			for (Direction facing : Direction.values()) {
				BlockPos rock = pos.relative(facing.getOpposite());

				// Posé sur la roche, tourné vers l'espace, dans le même chunk que son support.
				if (facing.getUnitVec3().dot(way) > 0.35 && solid(asteroid, rock) && rock.getX() >> 4 == pos.getX() >> 4 && rock.getZ() >> 4 == pos.getZ() >> 4)
					spots.add(new Crystal(pos.immutable(), facing));
			}
		}

		// Ordre propre à l'astéroïde, les plus proches du centre d'abord en moyenne.
		spots.sort(Comparator.comparingDouble(spot -> unit(key, spot.pos().getX(), spot.pos().getY(), spot.pos().getZ()) * 8 + spot.pos().distSqr(surface)));
		int count = Math.min(5 + (int)(asteroid.radius() / 30) + (int)(unit(key, surface.getX(), surface.getY(), surface.getZ()) * 3), 10);

		for (Crystal spot : spots)
			if (crystals.size() < count && crystals.stream().allMatch(other -> other.pos().distSqr(spot.pos()) >= 2))
				crystals.add(spot);

		if (crystals.size() < 4)
			return null;

		for (double up = at + 2; up < at + 10; up += 0.5) {
			Vec3 guard = center.add(way.scale(up)).subtract(0, 0.95, 0);

			if (free(asteroid, guard) && crystals.stream().noneMatch(crystal -> new AABB(crystal.pos()).intersects(guard.x - 0.8, guard.y - 0.2, guard.z - 0.8, guard.x + 0.8, guard.y + 2.1, guard.z + 0.8)))
				return new Nest(surface, crystals, guard);
		}

		return null;
	}

	private static boolean solid(Asteroid asteroid, BlockPos pos) {
		return asteroid.material(pos.getX(), pos.getY(), pos.getZ()) != AsteroidMaterial.EMPTY;
	}

	/** Place libre pour un Pallastre, tirée au hasard à 22 blocs au plus de cet affleurement ; null si l'essai tombe mal. */
	public static @Nullable Vec3 perch(ServerLevel level, Nest nest) {
		RandomSource random = level.getRandom();
		Vec3 way = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
		Vec3 feet = nest.guard().add(way.scale(1 + random.nextDouble() * 21));
		AABB box = new AABB(feet.x - 0.7, feet.y, feet.z - 0.7, feet.x + 0.7, feet.y + 2, feet.z + 0.7);
		return level.noCollision(box) ? feet : null;
	}

	/** Place pour un Pallastre (1,2 x 1,9), avec un peu de marge. */
	private static boolean free(Asteroid asteroid, Vec3 feet) {
		return BlockPos.betweenClosedStream(BlockPos.containing(feet.add(-0.8, -0.2, -0.8)), BlockPos.containing(feet.add(0.8, 2.1, 0.8))).noneMatch(pos -> solid(asteroid, pos));
	}

	/** Pose les cristaux de ce chunk tout juste rempli, et les Pallastres dont l'affleurement y est centré. */
	public static void decorate(AsteroidChunkGenerator generator, WorldGenLevel level, ChunkAccess chunk) {
		LevelChunkSection[] sections = chunk.getSections();
		int low = -1, high = -1;

		for (int i = 0; i < sections.length; i++)
			if (!sections[i].hasOnlyAir()) {
				low = low < 0 ? i : low;
				high = i;
			}

		if (low < 0)
			return;

		ServerLevel server = level.getLevel();
		AsteroidField field = generator.field(server.getChunkSource().randomState());
		ChunkPos pos = chunk.getPos();
		int x0 = pos.getMinBlockX(), z0 = pos.getMinBlockZ(), y0 = chunk.getMinY() + low * 16, y1 = chunk.getMinY() + high * 16 + 15;

		for (Asteroid asteroid : field.intersecting(x0, y0, z0, x0 + 15, y1, z0 + 15)) {
			long key = key(level.getSeed(), asteroid);

			for (Nest nest : of(level.getSeed(), field, asteroid)) {
				BlockPos s = nest.surface();

				for (Crystal crystal : nest.crystals())
					if (crystal.pos().getX() >> 4 == pos.x() && crystal.pos().getZ() >> 4 == pos.z() && chunk.getBlockState(crystal.pos()).isAir())
						chunk.setBlockState(crystal.pos(), Olivine.CRYSTAL.defaultBlockState().setValue(AmethystClusterBlock.FACING, crystal.facing()), 2);

				if (s.getX() >> 4 == pos.x() && s.getZ() >> 4 == pos.z() && SpaceCraftMobs.TYPES.get(MobKind.PALLASTRE).create(server, EntitySpawnReason.CHUNK_GENERATION) instanceof Pallastre guard) {
					guard.snapTo(nest.guard().x, nest.guard().y, nest.guard().z, (float)(unit(key, s.getX(), s.getY(), s.getZ()) * 360), 0);
					guard.settle(nest.guard());
					level.addFreshEntity(guard);
				}
			}
		}
	}

	/** Les affleurements de l'astéroïde gardé depuis {@code home}. */
	public static List<Nest> around(ServerLevel level, Vec3 home) {
		if (!(level.getChunkSource().getGenerator() instanceof AsteroidChunkGenerator generator))
			return List.of();

		AsteroidField field = generator.field(level.getChunkSource().randomState());
		BlockPos pos = BlockPos.containing(home);

		for (Asteroid asteroid : field.intersecting(pos.getX() - 12, pos.getY() - 12, pos.getZ() - 12, pos.getX() + 12, pos.getY() + 12, pos.getZ() + 12)) {
			List<Nest> nests = of(level.getSeed(), field, asteroid);

			if (nests.stream().anyMatch(nest -> nest.guard().distanceToSqr(home) < 36))
				return nests;
		}

		return List.of();
	}

	/** Astéroïdes tels que le monde les a générés, sans ce que les joueurs ont creusé ou construit. */
	public record Rocks(List<Asteroid> asteroids) {
		public boolean solid(BlockPos pos) {
			for (Asteroid asteroid : this.asteroids)
				if (pos.getX() >= asteroid.minX() && pos.getX() <= asteroid.maxX() && pos.getY() >= asteroid.minY() && pos.getY() <= asteroid.maxY()
						&& pos.getZ() >= asteroid.minZ() && pos.getZ() <= asteroid.maxZ() && Nests.solid(asteroid, pos))
					return true;

			return false;
		}

		/** Case vide avec de la roche à {@code reach} blocs au plus, dans l'une des six directions. */
		public boolean beside(BlockPos pos, int reach) {
			return !solid(pos) && walls(pos, reach) > 0;
		}

		/** Creux : case vide avec de la roche dans au moins quatre des six directions. */
		public boolean hollow(BlockPos pos) {
			return !solid(pos) && walls(pos, 10) >= 4;
		}

		private int walls(BlockPos pos, int reach) {
			int walls = 0;

			for (Direction side : Direction.values())
				for (int i = 1; i <= reach; i++)
					if (solid(pos.relative(side, i))) {
						walls++;
						break;
					}

			return walls;
		}
	}

	/** Astéroïdes à {@code range} blocs au plus de ce point ; null s'il n'y en a aucun. */
	public static @Nullable Rocks rocks(ServerLevel level, Vec3 at, double range) {
		if (!(level.getChunkSource().getGenerator() instanceof AsteroidChunkGenerator generator))
			return null;

		List<Asteroid> found = generator.field(level.getChunkSource().randomState()).intersecting(Mth.floor(at.x - range), Mth.floor(at.y - range), Mth.floor(at.z - range),
				Mth.ceil(at.x + range), Mth.ceil(at.y + range), Mth.ceil(at.z + range));
		return found.isEmpty() ? null : new Rocks(found);
	}

	public enum State { LEFT, MINED, UNLOADED }

	/** Reste-t-il de l'olivine dans cet affleurement ? */
	public static State state(ServerLevel level, Nest nest) {
		BlockPos from = nest.surface().offset(-REACH, -REACH, -REACH), to = nest.surface().offset(REACH, REACH, REACH);

		if (!level.hasChunksAt(from, to))
			return State.UNLOADED;

		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			var block = level.getBlockState(pos);

			if (block.is(Olivine.CRYSTAL) || block.is(Olivine.ORE) || block.is(Olivine.DEEPSLATE_ORE))
				return State.LEFT;
		}

		return State.MINED;
	}

	/** Affleurement d'olivine le plus proche de ce point, null s'il n'y en a pas à moins de {@code distance} blocs. */
	public static @Nullable Nest nearest(ServerLevel level, Vec3 from, double distance) {
		if (!(level.getChunkSource().getGenerator() instanceof AsteroidChunkGenerator generator))
			return null;

		AsteroidField field = generator.field(level.getChunkSource().randomState());
		Nest best = null;

		for (AsteroidField.Group group : field.groupsNear(from.x, from.y, from.z, distance))
			for (Asteroid asteroid : group.members())
				for (Nest nest : of(level.getSeed(), field, asteroid))
					if (best == null || nest.guard().distanceToSqr(from) < best.guard().distanceToSqr(from))
						best = nest;

		return best;
	}
}
