package fr.spacedeco.field;

import com.spacecraft.grid.construction.BuildStage;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Un passage entouré de blocs de cadre, dans un plan. N'importe quelle forme convient, du moment que le tour est complet.
 *
 * @param layers les cases du passage, rangées du cadre vers le centre : le voile s'étend dans cet ordre
 * @param ring   les blocs de cadre qui touchent le passage
 * @param cells  toutes les cases du passage
 */
public record FieldPlane(Direction.Axis axis, List<long[]> layers, LongLinkedOpenHashSet ring, LongLinkedOpenHashSet cells) {
	public static final int MAX_CELLS = 2304;
	private static final Direction[][] SIDES = new Direction[3][];

	static {
		for (Direction.Axis axis : Direction.Axis.values()) {
			List<Direction> sides = new ArrayList<>();
			for (Direction direction : Direction.values()) {
				if (direction.getAxis() != axis) {
					sides.add(direction);
				}
			}
			SIDES[axis.ordinal()] = sides.toArray(new Direction[0]);
		}
	}

	/** Résultat d'une recherche : un passage, ou la raison de l'échec. */
	public record Search(@Nullable FieldPlane plane, @Nullable BlockPos obstacle, boolean unloaded) {
		static final Search OPEN = new Search(null, null, false);
		static final Search UNLOADED = new Search(null, null, true);
	}

	public static Direction[] sides(Direction.Axis axis) {
		return SIDES[axis.ordinal()];
	}

	public static boolean isFrame(BlockState state) {
		return state.getBlock() instanceof FieldFrameBlock && BuildStage.isOperational(state);
	}

	static boolean isVeil(BlockState state, Direction.Axis axis) {
		return state.getBlock() instanceof FieldVeilBlock && state.getValue(FieldVeilBlock.AXIS) == axis;
	}

	static boolean holds(BlockState state, Direction.Axis axis) {
		return isFrame(state) || isVeil(state, axis);
	}

	private static boolean free(BlockState state, Direction.Axis axis) {
		return state.isAir() || isVeil(state, axis);
	}

	public int size() {
		return cells.size();
	}

	public boolean contains(BlockPos cell) {
		return cells.contains(cell.asLong());
	}

	/** Cherche le passage qui contient {@code start}. */
	public static Search find(BlockPos start, Direction.Axis axis, int maxSide, Predicate<BlockPos> loaded, Function<BlockPos, BlockState> blocks) {
		if (!loaded.test(start)) {
			return Search.UNLOADED;
		}
		if (!free(blocks.apply(start), axis)) {
			return Search.OPEN;
		}
		// Tri rapide : depuis cette case, on doit voir un bloc de cadre dans les quatre sens.
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		BlockPos obstacle = null;
		int missing = 0;
		for (Direction side : sides(axis)) {
			cursor.set(start);
			boolean frame = false;
			for (int i = 0; i < maxSide; i++) {
				cursor.move(side);
				if (!loaded.test(cursor)) {
					return Search.UNLOADED;
				}
				BlockState state = blocks.apply(cursor);
				if (isFrame(state)) {
					frame = true;
					break;
				}
				if (!free(state, axis)) {
					obstacle = cursor.immutable();
					break;
				}
			}
			// Un côté sans cadre peut être un obstacle à signaler ; sans rien du tout, ou deux, inutile de continuer.
			if (!frame && (obstacle == null || ++missing > 1)) {
				return Search.OPEN;
			}
		}
		if (obstacle != null) {
			return new Search(null, obstacle, false);
		}
		LongLinkedOpenHashSet ring = new LongLinkedOpenHashSet();
		LongLinkedOpenHashSet cells = new LongLinkedOpenHashSet();
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
		cells.add(start.asLong());
		queue.enqueue(start.asLong());
		Long2IntLinkedOpenHashMap depth = new Long2IntLinkedOpenHashMap();
		LongArrayFIFOQueue rim = new LongArrayFIFOQueue();
		while (!queue.isEmpty()) {
			long cell = queue.dequeueLong();
			boolean edge = false;
			for (Direction side : sides(axis)) {
				cursor.set(cell).move(side);
				long key = cursor.asLong();
				if (cells.contains(key)) {
					continue;
				}
				if (!loaded.test(cursor)) {
					return Search.UNLOADED;
				}
				BlockState state = blocks.apply(cursor);
				if (isFrame(state)) {
					ring.add(key);
					edge = true;
				} else if (free(state, axis)) {
					if (cells.size() >= MAX_CELLS || Math.abs(cursor.getX() - start.getX()) >= maxSide
						|| Math.abs(cursor.getY() - start.getY()) >= maxSide || Math.abs(cursor.getZ() - start.getZ()) >= maxSide) {
						return Search.OPEN;
					}
					cells.add(key);
					queue.enqueue(key);
				} else {
					return new Search(null, cursor.immutable(), false);
				}
			}
			if (edge) {
				depth.put(cell, 0);
				rim.enqueue(cell);
			}
		}
		List<List<Long>> layers = new ArrayList<>();
		while (!rim.isEmpty()) {
			long cell = rim.dequeueLong();
			int at = depth.get(cell);
			while (layers.size() <= at) {
				layers.add(new ArrayList<>());
			}
			layers.get(at).add(cell);
			for (Direction side : sides(axis)) {
				long key = cursor.set(cell).move(side).asLong();
				if (cells.contains(key) && !depth.containsKey(key)) {
					depth.put(key, at + 1);
					rim.enqueue(key);
				}
			}
		}
		return new Search(new FieldPlane(axis, layers.stream().map(l -> l.stream().mapToLong(Long::longValue).toArray()).toList(), ring, cells), null, false);
	}
}
