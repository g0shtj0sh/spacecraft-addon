package fr.spacedeco.neon;

import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * À quoi se raccorde un néon automatique. Rien n'est gardé dans le bloc : on regarde les voisins au moment de dessiner, donc poser ou
 * casser un néon ne coûte rien au serveur. Deux bits par côté.
 */
public final class NeonLinks {
	public static final int NONE = 0, FLAT = 1, INNER = 2, OUTER = 3;

	private static final Map<ShapeOrientation, Direction[]> TURNED = new EnumMap<>(ShapeOrientation.class);

	static {
		for (ShapeOrientation orientation : ShapeOrientation.values()) {
			TURNED.put(orientation, Arrays.stream(Neon.SIDES).map(orientation.rotation()::apply).toArray(Direction[]::new));
		}
	}

	private NeonLinks() {
	}

	/** Les quatre côtés d'un néon ainsi tourné, dans l'ordre de {@link Neon#SIDES}. À ne pas modifier. */
	public static Direction[] sides(ShapeOrientation orientation) {
		return TURNED.get(orientation);
	}

	public static int side(int links, int side) {
		return links >> side * 2 & 3;
	}

	/** Les quatre côtés sont donnés dans l'ordre de {@link Neon#SIDES}, déjà tournés dans le monde. */
	public static int of(BlockGetter level, BlockPos pos, Direction base, Direction[] sides, NeonMount mount) {
		int links = 0;
		BlockState above = level.getBlockState(pos.relative(base.getOpposite()));
		for (int i = 0; i < 4; i++) {
			links |= link(level, pos, base, sides[i], mount, above) << i * 2;
		}
		return links;
	}

	/** Ce qui continue le tube de ce côté. {@code above} : le bloc devant, le même pour les quatre côtés. */
	private static int link(BlockGetter level, BlockPos pos, Direction base, Direction side, NeonMount mount, BlockState above) {
		BlockPos next = pos.relative(side);
		if (opens(level.getBlockState(next), side.getOpposite(), base, mount)) {
			return FLAT;
		}
		if (opens(above, base, side, mount)) {
			return INNER;
		}
		BlockState around = level.getBlockState(next.relative(base));
		if (!opens(around, base.getOpposite(), side.getOpposite(), mount)) {
			return NONE;
		}
		// Un seul des deux dessine le bout qui dépasse de l'angle.
		Neon other = (Neon) around.getBlock();
		boolean mine = other.shape().kind != NeonShape.Kind.OUTER && (!other.shape().auto() || base.ordinal() < side.getOpposite().ordinal());
		return mine ? OUTER : FLAT;
	}

	/** Les bouts de tube d'une forme choisie que rien ne continue : ils reçoivent un embout. Un bit par côté. */
	public static int loose(BlockGetter level, BlockPos pos, Direction base, Direction[] sides, NeonMount mount, int open) {
		if (open == 0) {
			return 0;
		}
		BlockState above = level.getBlockState(pos.relative(base.getOpposite()));
		int loose = 0;
		for (int i = 0; i < 4; i++) {
			loose |= (open >> i & 1) != 0 && link(level, pos, base, sides[i], mount, above) == NONE ? 1 << i : 0;
		}
		return loose;
	}

	private static boolean opens(BlockState state, Direction side, Direction wall, NeonMount mount) {
		return state.getBlock() instanceof Neon neon && neon.mount() == mount && neon.opens(state, side, wall);
	}

	/** La forme à plat qui relie ces côtés, et de combien de quarts de tour (sens inverse des aiguilles) la tourner. */
	public record Joint(NeonShape shape, int turns) {
	}

	public static Joint joint(int links, boolean round) {
		boolean right = side(links, 0) != 0, top = side(links, 1) != 0, left = side(links, 2) != 0, bottom = side(links, 3) != 0;
		// Un tube qui change de mur arrive tout droit : pas de courbe à cet endroit.
		for (int i = 0; i < 4; i++) {
			round &= side(links, i) <= FLAT;
		}
		int count = (right ? 1 : 0) + (top ? 1 : 0) + (left ? 1 : 0) + (bottom ? 1 : 0);
		return switch (count) {
			case 0 -> new Joint(NeonShape.DOT, 0);
			case 1 -> new Joint(NeonShape.END, left ? 0 : bottom ? 1 : right ? 2 : 3);
			case 4 -> new Joint(round ? NeonShape.CROSS_ROUND : NeonShape.CROSS, 0);
			case 3 -> new Joint(round ? NeonShape.TEE_ROUND : NeonShape.TEE, !top ? 0 : !left ? 1 : !bottom ? 2 : 3);
			default -> left && right ? new Joint(NeonShape.LINE, 0) : top && bottom ? new Joint(NeonShape.LINE, 1)
				: new Joint(round ? NeonShape.CURVE : NeonShape.CORNER, left && bottom ? 0 : bottom ? 1 : right ? 2 : 3);
		};
	}
}
