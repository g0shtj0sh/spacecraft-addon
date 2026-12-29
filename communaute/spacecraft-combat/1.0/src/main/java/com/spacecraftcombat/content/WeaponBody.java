package com.spacecraftcombat.content;

import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/**
 * Corps d'une arme : empreinte et bouche relevées sur son modèle (unités de 1/16 de bloc, avant vers −z, centré en x et z, base à y = 0).
 */
public record WeaponBody(String id, Shape shape, double muzzleY, double muzzleZ) {
	/** Empreintes des modèles ; le canon peut dépasser devant le bloc. */
	public enum Shape {
		SMALL(1, 2, 1), LARGE(2, 2, 2), LONG(1, 1, 3), CELL(1, 1, 1), WIDE(2, 2, 1);

		private final int x;
		private final int y;
		private final int z;
		private final BlockPos main;

		Shape(int x, int y, int z) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.main = new BlockPos((x - 1) / 2, 0, (z - 1) / 2);
		}

		MultiCellSpec spec() {
			MultiCellSpec.Builder builder = MultiCellSpec.box(x, y, z).mountOut().main(main.getX(), main.getY(), main.getZ()).allLightPassing();
			for (int cx = 0; cx < x; cx++) {
				for (int cz = 0; cz < z; cz++) {
					builder.conveyorPort(cx, 0, cz, Direction.DOWN);
				}
				builder.conveyorPort(cx, 0, z - 1, Direction.SOUTH);
			}
			for (int cz = 0; cz < z; cz++) {
				builder.conveyorPort(0, 0, cz, Direction.WEST);
				builder.conveyorPort(x - 1, 0, cz, Direction.EAST);
			}
			return builder.build();
		}

		/** Même empreinte pour l'électronique : posée droite, face vers le joueur, sans convoyeur. */
		MultiCellSpec console() {
			return MultiCellSpec.box(x, y, z).upright().main(main.getX(), main.getY(), main.getZ()).allLightPassing().build();
		}

		public int cells() {
			return x * y * z;
		}
	}

	private static final Map<String, WeaponBody> ALL = new LinkedHashMap<>();

	static {
		add("heavy_machinegun", Shape.SMALL, 17, -40);
		add("autocannon", Shape.SMALL, 16.3, -40.4);
		add("heavy_cannon", Shape.LARGE, 21, -57);
		add("flak", Shape.SMALL, 17.4, -14.6);
		add("ion_cannon", Shape.SMALL, 17.4, -34.4);
		add("heavy_ion", Shape.LARGE, 23.4, -44.4);
		add("light_plasma", Shape.SMALL, 16.2, -19.6);
		add("medium_plasma", Shape.SMALL, 17.4, -29.4);
		add("heavy_plasma", Shape.LARGE, 22.6, -37.2);
		add("light_missile", Shape.SMALL, 17, -12.2);
		add("heavy_missile", Shape.LARGE, 24.6, -38);
		add("torpedo", Shape.LARGE, 12.5, -41.4);
		add("artillery", Shape.SMALL, 17.4, -28.1);
		add("railgun", Shape.LONG, 7.8, -65.4);
		add("light_laser", Shape.SMALL, 16.4, -33.7);
		add("heavy_laser", Shape.LARGE, 22.4, -54);
		add("emp_cannon", Shape.SMALL, 18, -27.4);
		add("disruptor", Shape.SMALL, 18.8, -15.8);
	}

	private static void add(String id, Shape shape, double muzzleY, double muzzleZ) {
		ALL.put(id, new WeaponBody(id, shape, muzzleY, muzzleZ));
	}

	public static Map<String, WeaponBody> all() {
		return ALL;
	}

	public static WeaponBody of(String id) {
		return ALL.get(id);
	}

	/** Un point du modèle dans le repère de la grille. */
	public static Vec3 grid(Shape shape, BlockState state, BlockPos main, double x, double y, double z) {
		Vector3d local = new Vector3d(x / 16 + shape.x / 2.0 - shape.main.getX() - 0.5, y / 16 - shape.main.getY() - 0.5,
			z / 16 + shape.z / 2.0 - shape.main.getZ() - 0.5);
		FootprintBlock.orientation(state).rotation().transform(local.x, local.y, local.z, local);
		return Vec3.atCenterOf(main).add(local.x, local.y, local.z);
	}

	public Vec3 muzzle(BlockState state, BlockPos main) {
		return grid(shape, state, main, 0, muzzleY, muzzleZ);
	}

	/** Sortie de l'axe du canon hors de l'empreinte : le trajet jusqu'à la bouche est vérifié lui aussi. */
	public Vec3 breech(BlockState state, BlockPos main) {
		return grid(shape, state, main, 0, muzzleY, -shape.z * 8.0 - 0.5);
	}

	public static Vec3 axis(BlockState state) {
		return FootprintBlock.orientation(state).north().getUnitVec3();
	}
}
