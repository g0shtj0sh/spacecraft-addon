package fr.spaceradar;

import com.spacecraft.registry.ModBlocks;
import com.spacecraft.space.Asteroid;
import com.spacecraft.space.AsteroidField;
import com.spacecraft.space.AsteroidMaterial;
import com.spacecraft.space.AsteroidMaterial.Ore;
import fr.spaceradar.mixin.AsteroidAccessor;
import fr.spaceradar.mixin.AsteroidFieldAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Les gros gisements des astéroïdes, calculés comme le fait le générateur : pas besoin de charger les chunks. Tout est pur, hors du fil du serveur. */
final class OreDeposits {
	/** La frange d'un gisement va jusqu'à cette part de son rayon, au carré. */
	private static final double EDGE = 1.6;

	/** Un gisement intact. {@code reach} : du milieu à son bloc le plus loin. */
	record Deposit(Block ore, Vec3 middle, int blocks, double reach) {
	}

	private record Key(double x, double y, double z) {
	}

	private final Map<Key, List<Deposit>> known = new ConcurrentHashMap<>();

	List<Deposit> near(AsteroidField field, Vec3 origin, double range) {
		if (known.size() > 4000) {
			known.clear();
		}
		List<Deposit> found = new ArrayList<>();
		for (AsteroidField.Group group : field.groupsNear(origin.x, origin.y, origin.z, range + AsteroidField.MAX_GROUP_REACH)) {
			for (Asteroid asteroid : group.members()) {
				add(asteroid, origin, range, found);
			}
		}
		for (Asteroid asteroid : ((AsteroidFieldAccessor) (Object) field).spaceradar$fixed()) {
			add(asteroid, origin, range, found);
		}
		return found;
	}

	private void add(Asteroid asteroid, Vec3 origin, double range, List<Deposit> found) {
		if (!asteroid.kind().hasOres()) {
			return;
		}
		for (Deposit deposit : known.computeIfAbsent(new Key(asteroid.centerX(), asteroid.centerY(), asteroid.centerZ()), key -> measure(asteroid))) {
			if (deposit.middle.distanceTo(origin) <= range) {
				found.add(deposit);
			}
		}
	}

	private static List<Deposit> measure(Asteroid asteroid) {
		AsteroidAccessor a = (AsteroidAccessor) (Object) asteroid;
		double[] spheres = a.spaceradar$deposits();
		Ore[] ores = a.spaceradar$ores();
		double ax = 1 / a.spaceradar$invX(), ay = 1 / a.spaceradar$invY(), az = 1 / a.spaceradar$invZ();
		List<Deposit> out = new ArrayList<>();
		for (int i = 0; i < ores.length; i++) {
			double lx = spheres[i * 4] * ax, ly = spheres[i * 4 + 1] * ay, lz = spheres[i * 4 + 2] * az;
			Vec3 middle = new Vec3(asteroid.centerX() + a.spaceradar$m00() * lx + a.spaceradar$m10() * ly + a.spaceradar$m20() * lz,
				asteroid.centerY() + a.spaceradar$m01() * lx + a.spaceradar$m11() * ly + a.spaceradar$m21() * lz,
				asteroid.centerZ() + a.spaceradar$m02() * lx + a.spaceradar$m12() * ly + a.spaceradar$m22() * lz);
			double reach = Math.sqrt(spheres[i * 4 + 3] * EDGE) * Math.max(ax, Math.max(ay, az));
			int step = Math.max(1, (int) (reach / 8)), count = 0; // les géants : un bloc sur deux ou trois suffit
			double sq = reach * reach;
			for (int x = (int) Math.floor(middle.x - reach); x <= middle.x + reach; x += step) {
				for (int y = (int) Math.floor(middle.y - reach); y <= middle.y + reach; y += step) {
					for (int z = (int) Math.floor(middle.z - reach); z <= middle.z + reach; z += step) {
						if (middle.distanceToSqr(x + 0.5, y + 0.5, z + 0.5) <= sq) {
							int code = asteroid.material(x, y, z);
							count += AsteroidMaterial.isOre(code) && AsteroidMaterial.ore(code) == ores[i] ? 1 : 0;
						}
					}
				}
			}
			count *= step * step * step;
			if (count > OreScan.MIN_BLOCKS) {
				out.add(new Deposit(block(ores[i]), middle, count, reach));
			}
		}
		return List.copyOf(out);
	}

	private static Block block(Ore ore) {
		return ore.modOre() != null ? ModBlocks.ore(ore.modOre()) : ore == Ore.GOLD ? Blocks.GOLD_ORE : Blocks.IRON_ORE;
	}
}
