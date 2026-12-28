package fr.spaceradar;

import com.spacecraft.space.AsteroidChunkGenerator;
import com.spacecraft.space.AsteroidField;
import com.spacecraft.space.slice.SpaceSliceLevels;
import com.spacecraft.space.slice.SpaceSlices;
import fr.spaceradar.OreDeposits.Deposit;
import fr.spaceradar.OreIndex.Vein;
import fr.spaceradar.RadarPayloads.Contact;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

/** Le mode minerais : les filons de plus de cent blocs, jusqu'à un kilomètre. Le calcul se fait hors du fil du serveur. */
final class OreScan {
	static final int MAX_RANGE = 1000, MAX_VEINS = 64;
	/** Un filon compte à partir d'un bloc de plus. */
	static final int MIN_BLOCKS = 100;
	/** À partir de combien de blocs un filon a un point plus gros. */
	private static final int[] SIZES = {250, 600, 1500};

	private record Place(OreIndex index, AsteroidField field, Vec3 origin, double shift, long now, Set<Long> wanted) {
	}

	private OreScan() {
	}

	/** À appeler à chaque tick tant que le radar cherche des minerais. */
	static void tick(ServerLevel level) {
		OreIndex.of(level).tick();
	}

	static CompletableFuture<List<Contact>> start(ServerLevel level, Vec3 origin, int range) {
		List<Place> places = new ArrayList<>();
		OreIndex.of(level).want(origin, range);
		places.add(place(level, origin, 0));
		OptionalInt slice = SpaceSliceLevels.indexOf(level);
		SpaceSlices.Range slices = SpaceSliceLevels.range();
		if (slice.isPresent() && slices != null && slices.hasNeighbours(slice.getAsInt())) {
			for (int step = -1; step <= 1; step += 2) {
				double edge = step < 0 ? origin.y + SpaceSlices.HALF_PITCH : SpaceSlices.HALF_PITCH - origin.y;
				ServerLevel other = edge > range ? null : SpaceSliceLevels.level(level.getServer(), slices.neighbour(slice.getAsInt(), step));
				if (other != null && other != level) {
					double shift = step * SpaceSlices.PITCH;
					places.add(place(other, origin.subtract(0, shift, 0), shift));
				}
			}
		}
		return CompletableFuture.supplyAsync(() -> search(places, origin, range), Util.backgroundExecutor()).thenApplyAsync(found -> {
			places.forEach(place -> place.index.readSaved(place.wanted));
			return found;
		}, level.getServer());
	}

	private static Place place(ServerLevel level, Vec3 origin, double shift) {
		var source = level.getChunkSource();
		AsteroidField field = source.getGenerator() instanceof AsteroidChunkGenerator space ? space.field(source.randomState()) : null;
		return new Place(OreIndex.of(level), field, origin, shift, level.getGameTime(), new LinkedHashSet<>());
	}

	private static List<Contact> search(List<Place> places, Vec3 origin, int range) {
		List<Contact> out = new ArrayList<>();
		for (Place place : places) {
			List<Deposit> hidden = new ArrayList<>();
			if (place.field != null) {
				List<Deposit> near = place.index.deposits.near(place.field, place.origin, range);
				near.sort(Comparator.comparingDouble(deposit -> deposit.middle().distanceToSqr(place.origin)));
				for (Deposit deposit : near) {
					if (!place.index.covers(deposit.middle(), deposit.reach(), place.now, place.wanted)) {
						hidden.add(deposit);
						out.add(contact(new Vein(deposit.ore(), deposit.middle(), deposit.blocks()), place.shift));
					}
				}
			}
			for (Vein vein : place.index.veins(place.now)) {
				if (vein.middle().distanceTo(place.origin) <= range && !partOf(vein, hidden)) {
					out.add(contact(vein, place.shift));
				}
			}
		}
		out.sort(Comparator.comparingDouble(contact -> contact.place().distanceToSqr(origin)));
		return List.copyOf(out.subList(0, Math.min(MAX_VEINS, out.size())));
	}

	/** Un bout lu d'un gisement dont le reste n'est pas encore chargé : il est déjà compté. */
	private static boolean partOf(Vein vein, Collection<Deposit> hidden) {
		return hidden.stream().anyMatch(deposit -> deposit.ore() == vein.ore() && deposit.middle().distanceTo(vein.middle()) <= deposit.reach());
	}

	private static Contact contact(Vein vein, double shift) {
		int size = 0;
		while (size < SIZES.length && vein.blocks() >= SIZES[size]) {
			size++;
		}
		Vec3 place = vein.middle().add(0, shift, 0);
		long id = BlockPos.containing(place).asLong() * 0x9E3779B97F4A7C15L ^ 2;
		return new Contact(id, Optional.empty(), false, false, size, place, Vec3.ZERO, "", BuiltInRegistries.BLOCK.getId(vein.ore()), vein.blocks());
	}
}
