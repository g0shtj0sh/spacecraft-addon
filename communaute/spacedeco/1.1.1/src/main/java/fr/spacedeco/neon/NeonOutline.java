package fr.spacedeco.neon;

import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.multicell.FootprintBlock;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;

/** Ce qu'on vise avec la souris : un rectangle au ras du tube, pour toucher le mur juste à côté. On passe à travers les néons. */
final class NeonOutline {
	private record Key(NeonShape shape, NeonMount mount, ShapeOrientation orientation, int column, int row, int links) {
	}

	private final Neon neon;
	/** Les contours déjà faits de ce bloc, par sens puis par case, ou par raccords pour un néon automatique. */
	private final AtomicReferenceArray<VoxelShape> made;
	private final int kinds;

	NeonOutline(Neon neon) {
		this.neon = neon;
		this.kinds = neon.shape().auto() ? 256 : neon.shape().w * neon.shape().h;
		this.made = new AtomicReferenceArray<>(ShapeOrientation.values().length * kinds);
	}

	VoxelShape of(BlockState state, BlockGetter level, BlockPos pos) {
		ShapeOrientation orientation = FootprintBlock.orientation(state);
		NeonShape shape = neon.shape();
		int links = shape.auto() ? NeonLinks.of(level, pos, orientation.base(), NeonLinks.sides(orientation), neon.mount()) : 0;
		int column = neon.column(state), row = neon.row(state), at = orientation.ordinal() * kinds + (shape.auto() ? links : row * shape.w + column);
		VoxelShape outline = made.get(at);
		if (outline == null) {
			outline = make(new Key(shape, neon.mount(), orientation, column, row, links));
			made.set(at, outline);
		}
		return outline;
	}

	private static VoxelShape make(Key key) {
		int top = key.mount == NeonMount.FLUSH ? 5 : 11;
		NeonShape shape = key.shape;
		return switch (shape.kind) {
			case FLAT, SIGN -> {
				int[] at = shape.bounds(key.column, key.row);
				yield at == null ? box(key, 0, 0, 0, 32, 2, 32) : box(key, at[0], 0, at[1], at[2], top, at[3]);
			}
			case PLUG -> box(key, 0, 0, 12, 20, top, 20);
			case OUTER -> box(key, 0, 0, 12, 32, top, 20);
			case INNER -> Shapes.or(box(key, 0, 0, 12, 32, top, 20), box(key, 32 - top, 0, 12, 32, 32, 20));
			case AUTO -> {
				VoxelShape all = box(key, 11, 0, 11, 21, top, 21);
				for (int i = 0; i < 4; i++) {
					int link = NeonLinks.side(key.links, i);
					if (link != NeonLinks.NONE) {
						all = Shapes.or(all, arm(key, i, 16, 0, 32, top));
						if (link == NeonLinks.INNER) {
							all = Shapes.or(all, arm(key, i, 32 - top, 0, 32, 32));
						}
					}
				}
				yield all;
			}
		};
	}

	/** Un bras vers un côté : de {@code from} à {@code to} le long du bras, de {@code low} à {@code high} au-dessus du mur. */
	private static VoxelShape arm(Key key, int side, int from, int low, int to, int high) {
		return switch (side) {
			case 0 -> box(key, from, low, 12, to, high, 20);
			case 1 -> box(key, 12, low, from, 20, high, to);
			case 2 -> box(key, 32 - to, low, 12, 32 - from, high, 20);
			default -> box(key, 12, low, 32 - to, 20, high, 32 - from);
		};
	}

	/** Une boîte (u, hauteur, v) en pixels, tournée dans le monde. */
	private static VoxelShape box(Key key, int u0, int n0, int v0, int u1, int n1, int v1) {
		Vector3d a = key.orientation.rotation().transform(u0 / 32.0 - 0.5, n0 / 32.0 - 0.5, 0.5 - v0 / 32.0, new Vector3d());
		Vector3d b = key.orientation.rotation().transform(u1 / 32.0 - 0.5, n1 / 32.0 - 0.5, 0.5 - v1 / 32.0, new Vector3d());
		return Shapes.box(Math.min(a.x, b.x) + 0.5, Math.min(a.y, b.y) + 0.5, Math.min(a.z, b.z) + 0.5,
			Math.max(a.x, b.x) + 0.5, Math.max(a.y, b.y) + 0.5, Math.max(a.z, b.z) + 0.5);
	}
}
