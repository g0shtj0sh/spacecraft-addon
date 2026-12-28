package fr.spacedeco.neon;

import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.multicell.FootprintBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Un néon, quelle que soit sa taille. Repère du modèle : le mur en bas, u vers l'est, v vers le nord. */
public interface Neon {
	/** Les quatre côtés d'une case, dans l'ordre : droite, haut, gauche, bas. */
	Direction[] SIDES = {Direction.EAST, Direction.NORTH, Direction.WEST, Direction.SOUTH};

	NeonShape shape();

	NeonMount mount();

	/** Case du tracé : colonne et rangée, depuis le bas à gauche. */
	default int column(BlockState state) {
		return 0;
	}

	default int row(BlockState state) {
		return 0;
	}

	/**
	 * Un bout de tube sort-il de cette case par la face {@code side}, le long du mur {@code wall} ? Deux néons se raccordent quand
	 * leurs bouts se font face le long du même mur.
	 */
	default boolean opens(BlockState state, Direction side, Direction wall) {
		ShapeOrientation orientation = FootprintBlock.orientation(state);
		Direction base = orientation.base();
		NeonShape shape = shape();
		if (shape.auto()) {
			return side.getAxis() != wall.getAxis() && (wall == base || side == base.getOpposite());
		}
		if (wall == base) {
			int open = shape.openSides(column(state), row(state));
			for (int i = 0; i < 4; i++) {
				if ((open >> i & 1) != 0 && orientation.rotation().apply(SIDES[i]) == side) {
					return true;
				}
			}
			return false;
		}
		// L'autre bout d'un coin rentrant : il monte le long du deuxième mur.
		return shape.kind == NeonShape.Kind.INNER && side == base.getOpposite() && wall == orientation.rotation().apply(Direction.EAST);
	}
}
