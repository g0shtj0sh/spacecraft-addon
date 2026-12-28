package fr.spaceradar;

import com.spacecraft.combat.TurretTargeting;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.BlockGrid;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.staticgrid.StaticGrid;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.logic.ConstructResolver;
import com.spacecraft.logic.Crew;
import com.spacecraft.logic.GridOwners;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.space.slice.SpaceSliceLevels;
import com.spacecraft.space.slice.SpaceSlices;
import fr.spaceradar.RadarPayloads.Contact;
import fr.spaceradar.mixin.StaticGridManagerAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Ce qu'un radar trouve en un tour. Plus une grille est grosse, plus elle se voit de loin ; éteinte, deux fois moins loin. Un petit vaisseau
 * peut donc se cacher en coupant son courant.
 */
public final class RadarScan {
	public static final int MAX_RANGE = 2000, MIN_RANGE = 250, RANGE_STEP = 250;
	static final int MAX_CONTACTS = 24;
	/** En dessous, c'est un débris ou une lampe oubliée. */
	private static final int MIN_BLOCKS = 6;
	/** À partir de combien de blocs une grille est moyenne, grande, immense. */
	private static final int[] SIZES = {150, 700, 2500};
	/** Blocs regardés au plus pour trouver le milieu d'une base. */
	private static final int SAMPLES = 32;

	private record Found(Contact contact, double distance) {
	}

	private RadarScan() {
	}

	/** À combien de blocs cette grille se voit, au mieux. */
	public static double visibility(int blocks, boolean powered) {
		double reach = Math.clamp(250 + 50 * Math.sqrt(blocks), 300, MAX_RANGE);
		return powered ? reach : reach / 2;
	}

	static int size(int blocks) {
		int size = 0;
		while (size < SIZES.length && blocks >= SIZES[size]) {
			size++;
		}
		return size;
	}

	static List<Contact> scan(GridContext context, RadarBlockEntity radar, Vec3 origin, int range) {
		if (!(context.level() instanceof ServerLevel level)) {
			return List.of();
		}
		Set<BlockGrid> own = Collections.newSetFromMap(new IdentityHashMap<>());
		own.add(context.grid());
		for (GridContext linked : ConstructResolver.contexts(context)) {
			own.add(linked.grid());
		}
		Search search = new Search(origin, range, own, GridOwners.ownerOf(context, radar), GridOwners.ownerNameOf(context, radar));
		search.level(level, y -> y);
		// L'espace est coupé en tranches : le radar voit aussi celles du dessus et du dessous.
		OptionalInt slice = SpaceSliceLevels.indexOf(level);
		SpaceSlices.Range slices = SpaceSliceLevels.range();
		if (slice.isPresent() && slices != null && slices.hasNeighbours(slice.getAsInt())) {
			int here = slice.getAsInt();
			for (int step = -1; step <= 1; step += 2) {
				double edge = step < 0 ? origin.y + SpaceSlices.HALF_PITCH : SpaceSlices.HALF_PITCH - origin.y;
				ServerLevel other = edge > range ? null : SpaceSliceLevels.level(level.getServer(), slices.neighbour(here, step));
				if (other != null && other != level) {
					double shift = step * SpaceSlices.PITCH;
					search.level(other, y -> y + shift);
				}
			}
		}
		search.found.sort(Comparator.comparingDouble(Found::distance));
		return search.found.stream().limit(MAX_CONTACTS).map(Found::contact).toList();
	}

	private static final class Search {
		private final Vec3 origin;
		private final int range;
		private final Set<BlockGrid> own;
		private final @Nullable UUID owner;
		private final @Nullable String ownerName;
		private final List<Found> found = new ArrayList<>();

		private Search(Vec3 origin, int range, Set<BlockGrid> own, @Nullable UUID owner, @Nullable String ownerName) {
			this.origin = origin;
			this.range = range;
			this.own = own;
			this.owner = owner;
			this.ownerName = ownerName;
		}

		private void level(ServerLevel level, DoubleUnaryOperator height) {
			for (ShipEntity ship : ShipManager.get(level).ships()) {
				BoundingBox bounds = ship.getStorage().bounds();
				GridContext context = ship.gridContext();
				if (ship.isRemoved() || bounds == null || context == null || own.contains(context.grid())) {
					continue;
				}
				Vec3 middle = ship.getTransform().toWorld(new Vec3((bounds.minX() + bounds.maxX() + 1) / 2.0, (bounds.minY() + bounds.maxY() + 1) / 2.0,
					(bounds.minZ() + bounds.maxZ() + 1) / 2.0));
				add(level, height, middle, ship.getStorage().blockCount(), context, Optional.of(ship.getUUID()), null);
			}
			for (StaticGrid grid : ((StaticGridManagerAccessor) (Object) StaticGridManager.get(level)).spaceradar$grids()) {
				if (grid.size() < MIN_BLOCKS || own.contains(grid)) {
					continue;
				}
				Collection<SEBlockEntity> blocks = grid.blockEntities();
				double x = 0, y = 0, z = 0;
				int count = 0;
				SEBlockEntity first = null;
				for (SEBlockEntity block : blocks) {
					if (first == null || first.placer() == null) {
						first = block;
					}
					x += block.gridPos().getX();
					y += block.gridPos().getY();
					z += block.gridPos().getZ();
					if (++count == SAMPLES) {
						break;
					}
				}
				if (count > 0) {
					add(level, height, new Vec3(x / count + 0.5, y / count + 0.5, z / count + 0.5), grid.size(), grid.context(), Optional.empty(), first);
				}
			}
		}

		private void add(ServerLevel level, DoubleUnaryOperator height, Vec3 middle, int blocks, GridContext context, Optional<UUID> ship,
			@Nullable SEBlockEntity block) {
			if (blocks < MIN_BLOCKS) {
				return;
			}
			Vec3 place = new Vec3(middle.x, height.applyAsDouble(middle.y), middle.z);
			double distance = place.distanceTo(origin);
			if (distance > range) {
				return;
			}
			boolean powered = context.grid().power().lastReport().totalSupplied() > 1.0E-4;
			if (distance > visibility(blocks, powered)) {
				return;
			}
			UUID other = GridOwners.ownerOf(context, block);
			boolean ally = owner != null && other != null && Crew.sameCrew(level, owner, ownerName, other, GridOwners.ownerNameOf(context, block));
			long id = ship.map(uuid -> uuid.getMostSignificantBits() * 31 + uuid.getLeastSignificantBits())
				.orElseGet(() -> block == null ? 0 : block.gridPos().asLong() * 0x9E3779B97F4A7C15L ^ 1);
			Vec3 speed = context.ship().orElse(null) instanceof ShipEntity moving ? new TurretTargeting.ShipTarget(moving).velocity() : Vec3.ZERO;
			found.add(new Found(new Contact(id, ship, ally, powered, size(blocks), place, speed, ally ? Contact.clip(GridOwners.gridName(context)) : "", -1, 0), distance));
		}
	}
}
