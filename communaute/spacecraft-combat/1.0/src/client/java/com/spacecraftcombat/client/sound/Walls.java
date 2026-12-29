package com.spacecraftcombat.client.sound;

import com.spacecraft.combat.LargeWeaponBlock;
import com.spacecraft.combat.TurretBlock;
import com.spacecraft.combat.WeaponBlock;
import com.spacecraft.ship.storage.ShipBlockStorage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraftcombat.content.CombatBlock;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Épaisseur de mur entre l'oreille et une arme, en blocs pleins, dans le monde et dans tous les vaisseaux traversés. */
public final class Walls {
	/** Au-delà, le son est déjà au plus bas : inutile de compter plus loin. */
	private static final double MAX = 12;
	/** Autour de la source : l'arme elle-même ou le bloc touché ne masquent pas leur propre son. */
	private static final double SOURCE = 1.5;
	/** Écart des quatre lignes voisines : un pilier ne coupe pas le son, une ouverture proche le laisse passer. */
	private static final double SPREAD = 1.2;
	private static final Map<BlockState, Float> WEIGHTS = new IdentityHashMap<>();

	private Walls() {
	}

	private interface Grid {
		BlockState at(int x, int y, int z);
	}

	public static double between(ClientLevel level, Vec3 ear, Vec3 source) {
		double distance = ear.distanceTo(source);
		if (distance <= SOURCE) {
			return 0;
		}
		Vec3 way = source.subtract(ear).scale(1 / distance);
		Vec3 end = source.subtract(way.scale(SOURCE));
		List<ShipEntity> ships = new ArrayList<>();
		AABB box = new AABB(ear, end).inflate(SPREAD);
		ShipManager.get(level).collectIntersecting(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, ships);
		Vec3 side = way.cross(Math.abs(way.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(SPREAD);
		Vec3 up = side.cross(way);
		double sum = line(level, ships, ear, end, 0);
		double least = sum;
		if (sum == 0) {
			return 0;
		}
		for (Vec3 offset : new Vec3[] {side, side.reverse(), up, up.reverse()}) {
			Vec3 corner = ear.add(offset);
			double walls = line(level, ships, corner, end, line(level, ships, ear, corner, 0));
			least = Math.min(least, walls);
			sum += walls;
		}
		return 0.6 * least + 0.4 * sum / 5;
	}

	private static double line(ClientLevel level, List<ShipEntity> ships, Vec3 from, Vec3 to, double walls) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		walls = cross((x, y, z) -> level.getBlockState(pos.set(x, y, z)), from, to, walls);
		for (ShipEntity ship : ships) {
			ShipBlockStorage blocks = ship.getStorage();
			BoundingBox bounds = blocks.bounds();
			if (walls >= MAX || bounds == null) {
				continue;
			}
			Vec3 a = ship.getTransform().toLocal(from);
			Vec3 b = ship.getTransform().toLocal(to);
			AABB box = new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX() + 1, bounds.maxY() + 1, bounds.maxZ() + 1);
			Vec3 in = box.contains(a) ? a : box.clip(a, b).orElse(null);
			if (in != null) {
				walls = cross(blocks::getBlockState, in, box.contains(b) ? b : box.clip(b, a).orElse(b), walls);
			}
		}
		return Math.min(walls, MAX);
	}

	/** Suit la ligne case par case et ajoute la longueur passée dans chaque bloc, selon ce qu'il arrête. */
	private static double cross(Grid grid, Vec3 from, Vec3 to, double walls) {
		double length = from.distanceTo(to);
		if (length < 1.0E-6) {
			return walls;
		}
		Vec3 way = to.subtract(from).scale(1 / length);
		int x = (int) Math.floor(from.x);
		int y = (int) Math.floor(from.y);
		int z = (int) Math.floor(from.z);
		double nextX = next(from.x, way.x, x);
		double nextY = next(from.y, way.y, y);
		double nextZ = next(from.z, way.z, z);
		double done = 0;
		while (done < length && walls < MAX) {
			double leave = Math.min(length, Math.min(nextX, Math.min(nextY, nextZ)));
			BlockState state = grid.at(x, y, z);
			if (!state.isAir()) {
				walls += (leave - done) * weight(state);
			}
			done = leave;
			if (nextX <= nextY && nextX <= nextZ) {
				x += way.x > 0 ? 1 : -1;
				nextX += Math.abs(1 / way.x);
			} else if (nextY <= nextZ) {
				y += way.y > 0 ? 1 : -1;
				nextY += Math.abs(1 / way.y);
			} else {
				z += way.z > 0 ? 1 : -1;
				nextZ += Math.abs(1 / way.z);
			}
		}
		return walls;
	}

	private static double next(double from, double way, int cell) {
		return way == 0 ? Double.POSITIVE_INFINITY : ((way > 0 ? cell + 1 : cell) - from) / way;
	}

	/** Bloc plein 1, laine 2, vitre 0,6, bloc partiel (dalle, porte) 0,4, passage libre et armes 0. */
	private static float weight(BlockState state) {
		return WEIGHTS.computeIfAbsent(state, Walls::measure);
	}

	private static float measure(BlockState state) {
		if (state.getBlock() instanceof WeaponBlock || state.getBlock() instanceof LargeWeaponBlock || state.getBlock() instanceof TurretBlock || state.getBlock() instanceof CombatBlock) {
			return 0;
		}
		try {
			if (state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) {
				return 0;
			}
			if (!state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
				return 0.4F;
			}
		} catch (RuntimeException unknown) {
			// Forme qui dépend du monde, dans un autre mod : compté comme un bloc plein.
			return 1;
		}
		return state.is(BlockTags.WOOL) ? 2 : state.canOcclude() ? 1 : 0.6F;
	}
}
