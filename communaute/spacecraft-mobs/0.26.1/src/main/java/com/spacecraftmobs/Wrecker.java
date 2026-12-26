package com.spacecraftmobs;

import com.spacecraftmobs.compat.Inhibitors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Efface les blocs du monde dans une boule, sans rien faire tomber : ni objet, ni contenu de coffre. Les voisins ne sont pas prévenus
 * (sable, eau, redstone), sinon chaque passage lancerait des milliers de mises à jour.
 */
final class Wrecker {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

	/** Dernier bloc effacé, pour les débris et le son. */
	@Nullable BlockState last;

	/** Boule de rayon {@code radius}. @param floor rien n'est touché sous cette hauteur ; @return le nombre de blocs effacés, {@code budget} au plus */
	int carve(ServerLevel level, Vec3 center, double radius, double floor, int budget) {
		double square = radius * radius;
		return sweep(level, center, radius, radius, radius, floor, budget, (dx, dy, dz) -> dx * dx + dy * dy + dz * dz <= square);
	}

	/**
	 * Tranche de tunnel, perpendiculaire à {@code dir} : rectangle aux coins arrondis de {@code width} de chaque côté, {@code up} au-dessus
	 * et {@code down} au-dessous du centre.
	 */
	int slice(ServerLevel level, Vec3 center, Vec3 dir, Vec3 side, Vec3 top, double thick, double width, double up, double down, double floor, int budget) {
		double high = Math.max(up, down);
		return sweep(level, center, Math.abs(dir.x) * thick + Math.abs(side.x) * width + Math.abs(top.x) * high, Math.abs(dir.y) * thick + Math.abs(side.y) * width + Math.abs(top.y) * high,
				Math.abs(dir.z) * thick + Math.abs(side.z) * width + Math.abs(top.z) * high, floor, budget, (dx, dy, dz) -> {
					if (Math.abs(dx * dir.x + dy * dir.y + dz * dir.z) > thick)
						return false;

					double u = (dx * side.x + dy * side.y + dz * side.z) / width, v = dx * top.x + dy * top.y + dz * top.z;
					v /= v > 0 ? up : down;
					u *= u;
					v *= v;
					return u * u + v * v <= 1;
				});
	}

	private interface Shape {
		boolean contains(double dx, double dy, double dz);
	}

	private int sweep(ServerLevel level, Vec3 center, double reachX, double reachY, double reachZ, double floor, int budget, Shape shape) {
		int count = 0, minY = Math.max(Mth.floor(Math.max(center.y - reachY, floor)), level.getMinY()), maxY = Math.min(Mth.floor(center.y + reachY), level.getMaxY());
		int minX = Mth.floor(center.x - reachX), maxX = Mth.floor(center.x + reachX), minZ = Mth.floor(center.z - reachZ), maxZ = Mth.floor(center.z + reachZ);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		// Ce que protège un inhibiteur reste en place.
		List<Inhibitors.Zone> zones = Inhibitors.zones(level, new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1));

		for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++)
			for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
				// Jamais de chunk chargé ou créé pour l'occasion.
				LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);

				if (chunk == null)
					continue;

				for (int sectionY = minY >> 4; sectionY <= maxY >> 4; sectionY++) {
					LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sectionY));

					if (section.hasOnlyAir())
						continue;

					for (int y = Math.max(minY, sectionY << 4); y <= Math.min(maxY, (sectionY << 4) + 15); y++)
						for (int x = Math.max(minX, chunkX << 4); x <= Math.min(maxX, (chunkX << 4) + 15); x++)
							for (int z = Math.max(minZ, chunkZ << 4); z <= Math.min(maxZ, (chunkZ << 4) + 15); z++) {
								if (!shape.contains(x + 0.5 - center.x, y + 0.5 - center.y, z + 0.5 - center.z) || !zones.isEmpty() && Inhibitors.covers(zones, new Vec3(x + 0.5, y + 0.5, z + 0.5)))
									continue;

								BlockState state = section.getBlockState(x & 15, y & 15, z & 15);

								// L'air, les liquides et l'incassable (bedrock, barrières) restent.
								if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.getDestroySpeed(level, pos.set(x, y, z)) < 0)
									continue;

								if (level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), FLAGS)) {
									this.last = state;

									if (++count >= budget)
										return count;
								}
							}
				}
			}

		return count;
	}
}
