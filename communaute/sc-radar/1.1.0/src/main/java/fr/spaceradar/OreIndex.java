package fr.spaceradar;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.phys.Vec3;

/**
 * Les vrais filons d'un monde, lus dans les chunks déjà créés, minerais moddés compris. Les chunks chargés sont lus peu à peu, au plus une
 * milliseconde par tick pour tous les radars ; les autres, seulement là où un gisement est attendu, sur le disque et hors du fil du serveur.
 */
final class OreIndex {
	private static final long BUDGET = 1_000_000;
	/** Un chunk chargé est relu après ce temps, un chunk du disque après l'autre (ticks). */
	private static final int FRESH = 1200, FRESH_DISK = 6000;
	private static final int MAX_READS = 8, MAX_CHUNKS = 30_000, SOLVE_EVERY = 100;
	/** Un petit morceau qui ne touche pas le bord de son chunk ne peut pas faire un gros filon. */
	private static final int RADIUS = OreScan.MAX_RANGE >> 4;
	private static final long[] SPIRAL = spiral();

	/** Un morceau de filon dans un chunk. {@code edge} : ses blocs au bord du chunk. */
	private record Piece(Block ore, int blocks, double x, double y, double z, long[] edge) {
	}

	/** Un chunk lu. {@code made} : faux s'il n'a encore jamais été créé. */
	private record Read(long at, boolean made, List<Piece> pieces) {
	}

	record Vein(Block ore, Vec3 middle, int blocks) {
	}

	private static final Map<ServerLevel, OreIndex> LEVELS = new IdentityHashMap<>();
	private static final Map<Block, Optional<Block>> ORES = new ConcurrentHashMap<>();

	private final ServerLevel level;
	private final PalettedContainerFactory factory;
	private final Map<Long, Read> chunks = new ConcurrentHashMap<>();
	private final LongLinkedOpenHashSet queue = new LongLinkedOpenHashSet();
	private final LongSet reading = new LongOpenHashSet();
	final OreDeposits deposits = new OreDeposits();
	private long ticked = -1;
	private volatile long solvedAt = Long.MIN_VALUE;
	private volatile List<Vein> solved = List.of();

	private OreIndex(ServerLevel level) {
		this.level = level;
		this.factory = PalettedContainerFactory.create(level.registryAccess());
	}

	static OreIndex of(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, OreIndex::new);
	}

	static void clear() {
		LEVELS.clear();
		ORES.clear();
	}

	// ---------------------------------------------------------------- minerais

	/** Le minerai de ce bloc, sans distinguer la version des abîmes ; {@code null} si ce n'en est pas un. */
	static Block ore(BlockState state) {
		return ORES.computeIfAbsent(state.getBlock(), OreIndex::family).orElse(null);
	}

	private static Optional<Block> family(Block block) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(block);
		if (!block.defaultBlockState().is(ConventionalBlockTags.ORES) && !id.getPath().endsWith("_ore")) {
			return Optional.empty(); // certains mods oublient la liste commune des minerais
		}
		String plain = id.getPath().replace("deepslate_", "");
		return Optional.of(BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath(id.getNamespace(), plain)).orElse(block));
	}

	// ---------------------------------------------------------------- lecture

	/** Demande la lecture des chunks chargés autour de ce radar. */
	void want(Vec3 origin, int range) {
		long now = level.getGameTime();
		int cx = (int) Math.floor(origin.x) >> 4, cz = (int) Math.floor(origin.z) >> 4;
		long most = (long) (range >> 4) * (range >> 4);
		for (long step : SPIRAL) {
			int dx = ChunkPos.getX(step), dz = ChunkPos.getZ(step);
			if ((long) dx * dx + (long) dz * dz > most) {
				break;
			}
			long key = ChunkPos.pack(cx + dx, cz + dz);
			Read read = chunks.get(key);
			if ((read == null || !read.made || now - read.at > FRESH) && level.getChunkSource().getChunkNow(cx + dx, cz + dz) != null) {
				queue.add(key);
			}
		}
	}

	/** Une fois par tick, même avec plusieurs radars. */
	void tick() {
		long now = level.getGameTime();
		if (ticked == now) {
			return;
		}
		ticked = now;
		long end = System.nanoTime() + BUDGET;
		while (!queue.isEmpty() && System.nanoTime() < end) {
			long key = queue.removeFirstLong();
			LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
			if (chunk != null) {
				LevelChunkSection[] sections = chunk.getSections();
				Map<Block, IntOpenHashSet> found = new HashMap<>();
				for (int i = 0; i < sections.length; i++) {
					collect(sections[i], i, found);
				}
				chunks.put(key, new Read(now, true, pieces(found, key)));
			}
		}
		if (chunks.size() > MAX_CHUNKS) {
			chunks.values().removeIf(read -> now - read.at > FRESH * 2);
		}
	}

	/** Lit sur le disque les chunks où un gisement est attendu, pour savoir s'il a déjà été miné. */
	void readSaved(Collection<Long> wanted) {
		for (long key : wanted) {
			if (reading.size() >= MAX_READS) {
				return;
			}
			ChunkPos pos = ChunkPos.unpack(key);
			if (level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null || !reading.add(key)) {
				continue;
			}
			long now = level.getGameTime();
			level.getChunkSource().chunkMap.read(pos).thenApplyAsync(tag -> saved(tag, key, now), Util.backgroundExecutor())
				.exceptionally(error -> new Read(now, false, List.of()))
				.thenAcceptAsync(read -> {
					reading.remove(key);
					Read last = chunks.get(key);
					if (last == null || last.at <= read.at) {
						chunks.put(key, read);
					}
				}, level.getServer());
		}
	}

	private Read saved(Optional<CompoundTag> tag, long key, long now) {
		SerializableChunkData data = tag.isEmpty() || !tag.get().getStringOr("Status", "").endsWith("full") ? null
			: SerializableChunkData.parse(level, factory, tag.get());
		if (data == null) {
			return new Read(now, false, List.of());
		}
		Map<Block, IntOpenHashSet> found = new HashMap<>();
		for (SerializableChunkData.SectionData section : data.sectionData()) {
			int index = level.getSectionIndexFromSectionY(section.y());
			if (section.chunkSection() != null && index >= 0 && index < level.getSectionsCount()) {
				collect(section.chunkSection(), index, found);
			}
		}
		return new Read(now, true, pieces(found, key));
	}

	private static void collect(LevelChunkSection section, int index, Map<Block, IntOpenHashSet> found) {
		if (section.hasOnlyAir() || !section.maybeHas(state -> ore(state) != null)) {
			return;
		}
		BlockState last = null;
		Block ore = null;
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					BlockState state = section.getBlockState(x, y, z);
					if (state != last) {
						last = state;
						ore = ore(state);
					}
					if (ore != null) {
						found.computeIfAbsent(ore, any -> new IntOpenHashSet()).add((index << 4 | y) << 8 | z << 4 | x);
					}
				}
			}
		}
	}

	/** Regroupe les blocs qui se touchent, même par un coin. */
	private List<Piece> pieces(Map<Block, IntOpenHashSet> found, long chunk) {
		if (found.isEmpty()) {
			return List.of();
		}
		int x0 = ChunkPos.getX(chunk) << 4, z0 = ChunkPos.getZ(chunk) << 4, y0 = level.getMinY();
		List<Piece> out = new ArrayList<>();
		IntArrayList stack = new IntArrayList();
		LongArrayList edge = new LongArrayList();
		found.forEach((ore, left) -> {
			while (!left.isEmpty()) {
				int start = left.iterator().nextInt();
				left.remove(start);
				stack.push(start);
				edge.clear();
				int count = 0;
				double sx = 0, sy = 0, sz = 0;
				while (!stack.isEmpty()) {
					int at = stack.popInt(), x = at & 15, z = at >> 4 & 15, y = at >> 8;
					count++;
					sx += x;
					sy += y;
					sz += z;
					if (x == 0 || x == 15 || z == 0 || z == 15) {
						edge.add(BlockPos.asLong(x0 + x, y0 + y, z0 + z));
					}
					for (int dy = -1; dy <= 1; dy++) {
						for (int dz = -1; dz <= 1; dz++) {
							for (int dx = -1; dx <= 1; dx++) {
								int nx = x + dx, ny = y + dy, nz = z + dz;
								if (nx >= 0 && nx < 16 && nz >= 0 && nz < 16 && ny >= 0 && left.remove(ny << 8 | nz << 4 | nx)) {
									stack.push(ny << 8 | nz << 4 | nx);
								}
							}
						}
					}
				}
				if (count > OreScan.MIN_BLOCKS || !edge.isEmpty()) {
					out.add(new Piece(ore, count, x0 + sx / count + 0.5, y0 + sy / count + 0.5, z0 + sz / count + 0.5, edge.toLongArray()));
				}
			}
		});
		return List.copyOf(out);
	}

	// ---------------------------------------------------------------- filons, hors du fil du serveur

	/** Recolle les morceaux d'un chunk à l'autre et garde les filons de plus de cent blocs. */
	synchronized List<Vein> veins(long now) {
		if (solvedAt != Long.MIN_VALUE && now - solvedAt < SOLVE_EVERY && now >= solvedAt) {
			return solved;
		}
		List<Piece> pieces = new ArrayList<>();
		chunks.values().forEach(read -> pieces.addAll(read.pieces));
		int[] root = new int[pieces.size()];
		Long2IntOpenHashMap edges = new Long2IntOpenHashMap();
		edges.defaultReturnValue(-1);
		for (int i = 0; i < root.length; i++) {
			root[i] = i;
			for (long pos : pieces.get(i).edge) {
				edges.put(pos, i);
			}
		}
		for (int i = 0; i < root.length; i++) {
			for (long pos : pieces.get(i).edge) {
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						for (int dy = -1; dy <= 1; dy++) {
							int other = edges.get(BlockPos.offset(pos, dx, dy, dz));
							if (other > i && pieces.get(other).ore == pieces.get(i).ore) {
								root[find(root, other)] = find(root, i);
							}
						}
					}
				}
			}
		}
		int[] blocks = new int[root.length];
		double[][] sums = new double[root.length][];
		for (int i = 0; i < root.length; i++) {
			Piece piece = pieces.get(i);
			int top = find(root, i);
			double[] sum = sums[top] == null ? sums[top] = new double[3] : sums[top];
			blocks[top] += piece.blocks;
			sum[0] += piece.x * piece.blocks;
			sum[1] += piece.y * piece.blocks;
			sum[2] += piece.z * piece.blocks;
		}
		List<Vein> out = new ArrayList<>();
		for (int i = 0; i < root.length; i++) {
			if (blocks[i] > OreScan.MIN_BLOCKS) {
				out.add(new Vein(pieces.get(i).ore, new Vec3(sums[i][0] / blocks[i], sums[i][1] / blocks[i], sums[i][2] / blocks[i]), blocks[i]));
			}
		}
		solvedAt = now;
		return solved = Collections.unmodifiableList(out);
	}

	private static int find(int[] root, int i) {
		while (root[i] != i) {
			i = root[i] = root[root[i]];
		}
		return i;
	}

	/** Vrai si tous les chunks autour de ce point ont été lus et existent ; ceux qui manquent ou qui sont vieux vont dans {@code wanted}. */
	boolean covers(Vec3 middle, double reach, long now, Collection<Long> wanted) {
		boolean all = true;
		for (int x = (int) Math.floor(middle.x - reach) >> 4; x <= (int) Math.floor(middle.x + reach) >> 4; x++) {
			for (int z = (int) Math.floor(middle.z - reach) >> 4; z <= (int) Math.floor(middle.z + reach) >> 4; z++) {
				long key = ChunkPos.pack(x, z);
				Read read = chunks.get(key);
				if (read == null || now - read.at > FRESH_DISK) {
					wanted.add(key);
				}
				all &= read != null && read.made;
			}
		}
		return all;
	}

	private static long[] spiral() {
		List<Long> steps = new ArrayList<>();
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				steps.add(ChunkPos.pack(x, z));
			}
		}
		steps.sort(java.util.Comparator.comparingInt(step -> ChunkPos.getX(step) * ChunkPos.getX(step) + ChunkPos.getZ(step) * ChunkPos.getZ(step)));
		return steps.stream().mapToLong(Long::longValue).toArray();
	}
}
