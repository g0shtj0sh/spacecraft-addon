package fr.spacecrash.wreck;

import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import fr.spacecrash.SpaceCrash;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** Pose une épave dans le monde : cratère et sillon sur Terre, débris flottants dans l'espace. */
public final class WreckPlacer {
	private static final int FLAGS = Block.UPDATE_CLIENTS;

	private WreckPlacer() {
	}

	public record Result(boolean placed, BlockPos at, int blocks, int containers, String reason) {
		static Result fail(BlockPos at, String reason) {
			return new Result(false, at, 0, 0, reason);
		}
	}

	/** Le passage du repère de l'épave au monde. */
	private record Frame(BlockPos anchor, BlockPos center, Rotation rotation) {
		BlockPos world(BlockPos local) {
			return anchor.offset(local.subtract(center).rotate(rotation));
		}
	}

	/**
	 * anchor : dans l'espace, le centre de l'épave ; sur Terre, la colonne où elle s'écrase.
	 */
	public static Result place(ServerLevel level, Wreck wreck, BlockPos anchor, Rotation rotation, boolean space, RandomSource random) {
		if (wreck.parts.isEmpty()) {
			return Result.fail(anchor, "épave vide");
		}
		if (!space && wreck.length > 0) {
			shear(wreck, 0.28F + random.nextFloat() * 0.17F);
		}
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (long key : wreck.parts.keySet()) {
			BlockPos pos = BlockPos.of(key);
			minX = Math.min(minX, pos.getX());
			minY = Math.min(minY, pos.getY());
			minZ = Math.min(minZ, pos.getZ());
			maxX = Math.max(maxX, pos.getX());
			maxY = Math.max(maxY, pos.getY());
			maxZ = Math.max(maxZ, pos.getZ());
		}
		BlockPos center;
		if (space) {
			center = new BlockPos((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2);
		} else {
			// La queue repose sur le sol, enfoncée d'un bloc ; le nez plonge dans la terre.
			int tailBottom = Integer.MAX_VALUE;
			int tailLimit = wreck.length > 0 ? minX + Math.max(2, wreck.length / 3) : maxX;
			for (long key : wreck.parts.keySet()) {
				BlockPos pos = BlockPos.of(key);
				if (pos.getX() <= tailLimit) {
					tailBottom = Math.min(tailBottom, pos.getY());
				}
			}
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, anchor.getX(), anchor.getZ()) - 1;
			BlockPos top = new BlockPos(anchor.getX(), ground, anchor.getZ());
			if (!level.getFluidState(top).isEmpty() || !level.getFluidState(top.above()).isEmpty()) {
				return Result.fail(top, "de l'eau ou de la lave");
			}
			if (ground <= level.getMinY() + 2) {
				return Result.fail(top, "pas de sol");
			}
			anchor = top;
			center = new BlockPos((minX + maxX) / 2, tailBottom, (minZ + maxZ) / 2);
		}
		Frame frame = new Frame(anchor, center, rotation);

		// Vérifie la place : on ne casse jamais une construction d'un joueur.
		int conflicts = 0;
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.parts.long2ObjectEntrySet()) {
			BlockPos pos = frame.world(BlockPos.of(entry.getLongKey()));
			if (level.isOutsideBuildHeight(pos)) {
				return Result.fail(pos, "hors des limites du monde");
			}
			BlockState existing = level.getBlockState(pos);
			if (existing.hasBlockEntity() || Parts.isSpaceCraft(existing)) {
				return Result.fail(pos, "une construction est déjà là");
			}
			if (space && !existing.isAir()) {
				conflicts++;
			}
		}
		if (space && conflicts > wreck.parts.size() * 0.03) {
			return Result.fail(anchor, "un astéroïde est dans le chemin");
		}

		if (!space && wreck.length > 0) {
			Direction back = rotation.rotate(Direction.WEST);
			crater(level, frame.world(wreck.impacts.isEmpty() ? Damage.noseOf(wreck) : wreck.impacts.getFirst()), 3 + random.nextInt(3), random);
			furrow(level, frame.world(new BlockPos(minX, center.getY(), (minZ + maxZ) / 2)), back, 10 + random.nextInt(11), wreck.kind.equals("freighter") ? 2 : 1, random);
		}
		if (!space) {
			clearAbove(level, wreck, frame);
		}

		List<BlockPos> unfinished = new ArrayList<>();
		List<Wreck.Stage> stages = new ArrayList<>();
		List<BlockPos> containers = new ArrayList<>();
		List<String> tables = new ArrayList<>();
		int blocks = 0;
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.parts.long2ObjectEntrySet()) {
			Wreck.Part part = entry.getValue();
			BlockPos pos = frame.world(BlockPos.of(entry.getLongKey()));
			if (part.isAir() && level.getBlockState(pos).isAir()) {
				continue;
			}
			blocks += set(level, pos, part, rotation, unfinished, stages) ? 1 : 0;
			if (part.loot() != null) {
				containers.add(pos);
				tables.add(part.loot());
			}
		}
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.debris.long2ObjectEntrySet()) {
			BlockPos pos = frame.world(BlockPos.of(entry.getLongKey()));
			if (!space) {
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
				pos = new BlockPos(pos.getX(), top, pos.getZ());
				if (!level.getFluidState(pos.below()).isEmpty()) {
					continue;
				}
			}
			if (level.isOutsideBuildHeight(pos) || !level.getBlockState(pos).canBeReplaced()) {
				continue;
			}
			blocks += set(level, pos, entry.getValue(), rotation, unfinished, stages) ? 1 : 0;
		}
		if (!space && wreck.length > 0 && random.nextFloat() < 0.75F) {
			smoke(level, wreck, frame, minX);
		}

		// L'usure : les blocs de SpaceCraft gardent une partie seulement de leurs composants.
		StaticGridManager grids = StaticGridManager.get(level);
		grids.flush();
		for (int i = 0; i < unfinished.size(); i++) {
			BlockPos pos = unfinished.get(i);
			ConstructionDefinition def = ConstructionDefinitions.get(level.getBlockState(pos));
			if (def == null) {
				continue;
			}
			try {
				GridContext context = grids.contextAt(pos);
				ConstructionService.set(context, pos, wear(def, stages.get(i), random));
			} catch (RuntimeException failure) {
				SpaceCrash.LOGGER.debug("Usure impossible en {}", pos, failure);
			}
		}

		int filled = 0;
		for (int i = 0; i < containers.size(); i++) {
			if (fill(level, containers.get(i), tables.get(i), random)) {
				filled++;
			}
		}
		return new Result(true, anchor, blocks, filled, "");
	}

	/** Le nez pique vers le sol : plus on avance, plus la coque descend. */
	private static void shear(Wreck wreck, float slope) {
		int start = wreck.length * 2 / 5;
		it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<Wreck.Part> next = new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.parts.long2ObjectEntrySet()) {
			next.put(sheared(BlockPos.of(entry.getLongKey()), start, slope).asLong(), entry.getValue());
		}
		wreck.parts.clear();
		wreck.parts.putAll(next);
		wreck.impacts.replaceAll(pos -> sheared(pos, start, slope));
	}

	private static BlockPos sheared(BlockPos pos, int start, float slope) {
		int drop = (int) Math.floor(Math.max(0, pos.getX() - start) * slope);
		return pos.below(drop);
	}

	private static boolean set(ServerLevel level, BlockPos pos, Wreck.Part part, Rotation rotation, List<BlockPos> unfinished, List<Wreck.Stage> stages) {
		BlockState state = Parts.rotate(part.state(), rotation);
		if (Parts.isSpaceCraft(state) && part.stage() != Wreck.Stage.COMPLETE) {
			String stage = switch (part.stage()) {
				case DAMAGED -> "damaged";
				case FRAME -> "frame";
				default -> "partial";
			};
			BlockState staged = Parts.with(state, "build_stage", stage);
			if (staged != state) {
				state = staged;
				unfinished.add(pos.immutable());
				stages.add(part.stage());
			}
		}
		return level.setBlock(pos, state, FLAGS) && !state.isAir();
	}

	private static ConstructionState wear(ConstructionDefinition def, Wreck.Stage stage, RandomSource random) {
		int units = def.unitCount();
		float max = def.maxIntegrity();
		return switch (stage) {
			case DAMAGED -> new ConstructionState(units, max * (0.4F + random.nextFloat() * 0.45F));
			case FRAME -> {
				int mounted = Math.max(1, Math.round(units * 0.25F));
				float integrity = Math.min(def.cumulative(mounted), max * 0.25F) * (0.5F + random.nextFloat() * 0.5F);
				yield new ConstructionState(mounted, Math.max(0.01F, integrity));
			}
			default -> {
				int mounted = Math.max(1, Math.round(units * (0.45F + random.nextFloat() * 0.4F)));
				if (mounted >= units && units > 1) {
					mounted = units - 1;
				}
				yield new ConstructionState(mounted, def.cumulative(mounted) * (0.85F + random.nextFloat() * 0.15F));
			}
		};
	}

	private static boolean fill(ServerLevel level, BlockPos pos, String table, RandomSource random) {
		BlockEntity blockEntity = level.getBlockEntity(pos);
		if (!(blockEntity instanceof Container container)) {
			return false;
		}
		ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(table));
		LootTable loot = level.getServer().reloadableRegistries().getLootTable(key);
		LootParams params = new LootParams.Builder(level)
			.withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
			.create(LootContextParamSets.CHEST);
		loot.fill(container, params, random.nextLong());
		blockEntity.setChanged();
		return true;
	}

	// ---------------------------------------------------------------- Terre

	private static boolean clearable(BlockState state) {
		return !state.isAir() && (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.canBeReplaced() && state.getFluidState().isEmpty());
	}

	private static BlockState scorched(RandomSource random, boolean core) {
		float roll = random.nextFloat();
		if (core) {
			return roll < 0.15F ? Blocks.MAGMA_BLOCK.defaultBlockState() : roll < 0.6F ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
		}
		return roll < 0.45F ? Blocks.COARSE_DIRT.defaultBlockState() : roll < 0.6F ? Blocks.TUFF.defaultBlockState() : roll < 0.75F ? Blocks.BLACKSTONE.defaultBlockState() : null;
	}

	private static void crater(ServerLevel level, BlockPos impact, int radius, RandomSource random) {
		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dz = -radius - 1; dz <= radius + 1; dz++) {
				double distance = Math.sqrt(dx * dx + dz * dz);
				if (distance > radius + 0.5) {
					continue;
				}
				int x = impact.getX() + dx;
				int z = impact.getZ() + dz;
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
				for (int y = top + 1; y <= top + 7; y++) {
					BlockPos above = new BlockPos(x, y, z);
					if (clearable(level.getBlockState(above))) {
						level.setBlock(above, Blocks.AIR.defaultBlockState(), FLAGS);
					}
				}
				double ratio = distance / radius;
				int depth = (int) Math.round((1.0 - ratio * ratio) * radius * 0.55);
				for (int y = top; y > top - depth; y--) {
					BlockPos pos = new BlockPos(x, y, z);
					if (level.getBlockState(pos).hasBlockEntity()) {
						continue;
					}
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
				}
				BlockPos floor = new BlockPos(x, top - depth, z);
				BlockState ground = level.getBlockState(floor);
				BlockState burnt = scorched(random, ratio < 0.4);
				if (burnt != null && ground.isSolidRender() && !ground.hasBlockEntity()) {
					level.setBlock(floor, burnt, FLAGS);
				}
			}
		}
	}

	private static void furrow(ServerLevel level, BlockPos tail, Direction back, int length, int width, RandomSource random) {
		Direction side = back.getClockWise();
		for (int i = 1; i <= length; i++) {
			for (int w = -width; w <= width; w++) {
				int x = tail.getX() + back.getStepX() * i + side.getStepX() * w;
				int z = tail.getZ() + back.getStepZ() * i + side.getStepZ() * w;
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
				for (int y = top + 1; y <= top + 4; y++) {
					BlockPos above = new BlockPos(x, y, z);
					if (clearable(level.getBlockState(above))) {
						level.setBlock(above, Blocks.AIR.defaultBlockState(), FLAGS);
					}
				}
				BlockPos pos = new BlockPos(x, top, z);
				BlockState ground = level.getBlockState(pos);
				if (!ground.isSolidRender() || ground.hasBlockEntity()) {
					continue;
				}
				boolean dig = (w == 0 || random.nextFloat() < 0.4F) && i < length * 0.8F;
				if (dig) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
					pos = pos.below();
					if (!level.getBlockState(pos).isSolidRender()) {
						continue;
					}
				}
				BlockState burnt = scorched(random, false);
				level.setBlock(pos, burnt == null ? Blocks.COARSE_DIRT.defaultBlockState() : burnt, FLAGS);
			}
		}
	}

	/** Enlève herbes, feuilles et troncs au-dessus de l'épave. */
	private static void clearAbove(ServerLevel level, Wreck wreck, Frame frame) {
		Long2IntOpenHashMap tops = new Long2IntOpenHashMap();
		for (long key : wreck.parts.keySet()) {
			BlockPos pos = frame.world(BlockPos.of(key));
			long column = BlockPos.asLong(pos.getX(), 0, pos.getZ());
			tops.put(column, Math.max(tops.getOrDefault(column, Integer.MIN_VALUE), pos.getY()));
		}
		for (Long2IntOpenHashMap.Entry entry : tops.long2IntEntrySet()) {
			BlockPos column = BlockPos.of(entry.getLongKey());
			for (int y = entry.getIntValue() + 1; y <= entry.getIntValue() + 10; y++) {
				BlockPos pos = new BlockPos(column.getX(), y, column.getZ());
				if (clearable(level.getBlockState(pos))) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
				}
			}
		}
	}

	/** Un feu de camp caché près des tuyères : une colonne de fumée qui se voit de loin. */
	private static void smoke(ServerLevel level, Wreck wreck, Frame frame, int minX) {
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.parts.long2ObjectEntrySet()) {
			BlockPos local = BlockPos.of(entry.getLongKey());
			if (!entry.getValue().isAir() || local.getX() > minX + 2) {
				continue;
			}
			Wreck.Part below = wreck.get(local.getX(), local.getY() - 1, local.getZ());
			if (below == null || below.isAir()) {
				continue;
			}
			BlockState fire = Parts.with(Parts.with(Blocks.CAMPFIRE.defaultBlockState(), "lit", "true"), "signal_fire", "true");
			level.setBlock(frame.world(local), fire, FLAGS);
			return;
		}
	}
}
