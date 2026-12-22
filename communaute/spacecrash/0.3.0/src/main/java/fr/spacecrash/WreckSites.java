package fr.spacecrash;

import com.mojang.serialization.Codec;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.space.SpaceRules;
import fr.spacecrash.wreck.Damage;
import fr.spacecrash.wreck.Designs;
import fr.spacecrash.wreck.Wreck;
import fr.spacecrash.wreck.WreckPlacer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Où apparaissent les épaves. Le monde est découpé en grandes cases ; chaque case a une chance
 * d'abriter une épave, à une place fixée par la graine du monde. L'épave se construit quand un
 * joueur passe assez près, une seule fois (le chunk garde la marque).
 */
public final class WreckSites {
	public static final AttachmentType<Boolean> DONE = AttachmentRegistry.createPersistent(SpaceCrash.id("site_done"), Codec.BOOL);

	private static final int SPACE_CELL = 512;
	private static final int EARTH_CELL = 416;
	private static final float SPACE_CHANCE = 0.3F;
	private static final float EARTH_CHANCE = 0.3F;
	private static final int NEAREST = 28;
	private static final int FARTHEST = 150;

	public record Site(int x, int z, String kind, long seed) {
	}

	private WreckSites() {
	}

	/** true : l'espace, false : la Terre, null : ni l'un ni l'autre (pas d'épaves). */
	public static @Nullable Boolean environment(ServerLevel level) {
		if (SpaceRules.isSpaceLike(level)) {
			return true;
		}
		return level.dimension() == Level.OVERWORLD ? false : null;
	}

	public static int cellSize(boolean space) {
		return space ? SPACE_CELL : EARTH_CELL;
	}

	public static @Nullable Site site(ServerLevel level, boolean space, int cellX, int cellZ) {
		long seed = level.getSeed() ^ level.dimension().toString().hashCode() * 0x9E3779B97F4A7C15L ^ cellX * 341873128712L ^ cellZ * 132897987541L;
		RandomSource random = RandomSource.create(seed);
		if (random.nextFloat() >= (space ? SPACE_CHANCE : EARTH_CHANCE)) {
			return null;
		}
		int size = cellSize(space);
		int margin = 48;
		int x = cellX * size + margin + random.nextInt(size - margin * 2);
		int z = cellZ * size + margin + random.nextInt(size - margin * 2);
		return new Site(x, z, pick(random, space), random.nextLong());
	}

	private static final String[] SPACE_KINDS = {"station", "debris", "fighter", "shuttle", "freighter", "probe", "pod", "miner", "corvette", "outpost"};
	private static final int[] SPACE_WEIGHTS = {12, 13, 11, 11, 9, 13, 8, 9, 9, 5};
	private static final String[] EARTH_KINDS = {"fighter", "shuttle", "freighter", "pod", "probe", "miner", "corvette", "outpost", "debris"};
	private static final int[] EARTH_WEIGHTS = {20, 18, 11, 15, 10, 8, 8, 6, 4};

	private static String pick(RandomSource random, boolean space) {
		String[] kinds = space ? SPACE_KINDS : EARTH_KINDS;
		int[] weights = space ? SPACE_WEIGHTS : EARTH_WEIGHTS;
		int total = 0;
		for (int weight : weights) {
			total += weight;
		}
		int roll = random.nextInt(total);
		for (int i = 0; i < kinds.length; i++) {
			roll -= weights[i];
			if (roll < 0) {
				return kinds[i];
			}
		}
		return kinds[0];
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 40 != 7) {
			return;
		}
		for (ServerLevel level : server.getAllLevels()) {
			Boolean space = environment(level);
			if (space == null) {
				continue;
			}
			for (ServerPlayer player : level.players()) {
				if (!player.isSpectator()) {
					around(level, space, player);
				}
			}
		}
	}

	private static void around(ServerLevel level, boolean space, ServerPlayer player) {
		int size = cellSize(space);
		int cellX = Math.floorDiv(player.getBlockX(), size);
		int cellZ = Math.floorDiv(player.getBlockZ(), size);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				Site site = site(level, space, cellX + dx, cellZ + dz);
				if (site == null) {
					continue;
				}
				double distance = Math.sqrt(Mth.square(site.x - player.getX()) + Mth.square(site.z - player.getZ()));
				if (distance >= NEAREST && distance <= FARTHEST) {
					build(level, site, space, player.getBlockY());
				}
			}
		}
	}

	private static boolean loaded(ServerLevel level, int x, int z, int radius) {
		int cx = x >> 4;
		int cz = z >> 4;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (level.getChunkSource().getChunkNow(cx + dx, cz + dz) == null) {
					return false;
				}
			}
		}
		return true;
	}

	public static boolean visited(ServerLevel level, Site site) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(site.x >> 4, site.z >> 4);
		return chunk != null && Boolean.TRUE.equals(chunk.getAttached(DONE));
	}

	/** Construit l'épave d'une case, si ce n'est pas déjà fait et que tout est chargé. */
	private static void build(ServerLevel level, Site site, boolean space, int nearY) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(site.x >> 4, site.z >> 4);
		if (chunk == null || Boolean.TRUE.equals(chunk.getAttached(DONE)) || !loaded(level, site.x, site.z, 3)) {
			return;
		}
		// Jamais sur un vaisseau : on attend qu'il soit parti.
		AABB zone = new AABB(site.x - 48, level.getMinY(), site.z - 48, site.x + 48, level.getMaxY(), site.z + 48);
		if (ShipManager.get(level).anyIntersecting(zone)) {
			return;
		}
		chunk.setAttached(DONE, true);
		chunk.markUnsaved();
		RandomSource random = RandomSource.create(site.seed);
		WreckPlacer.Result result = spawn(level, site.kind, new BlockPos(site.x, nearY, site.z), space, true, random);
		if (result.placed()) {
			SpaceCrash.LOGGER.info("Épave « {} » posée en {} ({} blocs, {} conteneurs)", site.kind, result.at().toShortString(), result.blocks(), result.containers());
		} else {
			SpaceCrash.LOGGER.info("Pas d'épave en {} : {}", result.at().toShortString(), result.reason());
		}
	}

	public static WreckPlacer.Result spawn(ServerLevel level, String kind, BlockPos at, boolean space, RandomSource random) {
		return spawn(level, kind, at, space, false, random);
	}

	/**
	 * Fabrique, abîme et pose une épave. Dans l'espace, essaie plusieurs hauteurs.
	 * offPath : l'épave se met nettement au-dessus ou au-dessous de la hauteur du joueur,
	 * pour ne pas surgir sur sa trajectoire.
	 */
	public static WreckPlacer.Result spawn(ServerLevel level, String kind, BlockPos at, boolean space, boolean offPath, RandomSource random) {
		Rotation rotation = Rotation.values()[random.nextInt(4)];
		if (!space) {
			Wreck wreck = Designs.create(kind, random);
			Damage.apply(wreck, random, false);
			return WreckPlacer.place(level, wreck, at, rotation, false, random);
		}
		int shift = offPath ? (random.nextBoolean() ? 1 : -1) * (36 + random.nextInt(45)) : 0;
		int base = Mth.clamp(at.getY() + shift, level.getMinY() + 24, level.getMaxY() - 24);
		WreckPlacer.Result last = null;
		int away = shift >= 0 ? 1 : -1;
		for (int offset : new int[] {0, 14 * away, 28 * away, -14 * away, -28 * away}) {
			Wreck wreck = Designs.create(kind, RandomSource.create(random.nextLong()));
			Damage.apply(wreck, random, true);
			last = WreckPlacer.place(level, wreck, new BlockPos(at.getX(), base + offset, at.getZ()), rotation, true, random);
			if (last.placed()) {
				return last;
			}
		}
		return last;
	}
}
