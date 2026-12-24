package fr.spacedeco.client;

import fr.spacedeco.field.FieldVeilBlock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** La vraie forme d'un bloc, au pixel près (16 par côté), tirée de son modèle. Calculée une fois par état de bloc. */
final class BlockMask {
	/** Avant {@link #EMPTY}, qui s'en sert à sa création. */
	private static final float[] NOTHING = new float[0];
	static final BlockMask EMPTY = new BlockMask();
	private static final int SIZE = 16;
	private static final Map<BlockState, BlockMask> KNOWN = new IdentityHashMap<>();
	private static BlockStateModelSet models;

	private final long[] bits = new long[SIZE * SIZE * SIZE / 64];
	/** Faces qui dépassent du bloc (tuyères, antennes) : quatre points x, y, z à la suite. */
	float[] over = NOTHING;

	private BlockMask() {
	}

	static BlockMask of(BlockState state) {
		if (state.isAir() || state.getBlock() instanceof FieldVeilBlock) {
			return EMPTY;
		}
		BlockStateModelSet current = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		if (models != current) {
			// Les ressources ont été rechargées.
			models = current;
			KNOWN.clear();
		}
		BlockMask mask = KNOWN.get(state);
		if (mask == null) {
			mask = build(state);
			KNOWN.put(state, mask);
		}
		return mask;
	}

	/** Le point (0 à 1 dans le bloc) est-il plein ? */
	boolean at(double x, double y, double z) {
		return get((int) (x * SIZE), (int) (y * SIZE), (int) (z * SIZE));
	}

	private boolean get(int x, int y, int z) {
		int i = y << 8 | z << 4 | x;
		return (bits[i >> 6] >>> (i & 63) & 1L) != 0L;
	}

	private void set(int x, int y, int z) {
		int i = y << 8 | z << 4 | x;
		bits[i >> 6] |= 1L << (i & 63);
	}

	private static BlockMask build(BlockState state) {
		BlockMask mask = new BlockMask();
		List<BlockStateModelPart> parts = new ArrayList<>();
		try {
			models.get(state).collectParts(RandomSource.create(42L), parts);
			for (BlockStateModelPart part : parts) {
				part.getQuads(null).forEach(mask::surface);
				for (Direction side : Direction.values()) {
					part.getQuads(side).forEach(mask::surface);
				}
			}
			mask.fill();
		} catch (RuntimeException e) {
			parts.clear();
		}
		if (!mask.any()) {
			// Dessiné autrement que par un modèle de bloc : sa forme de collision fait l'affaire.
			for (AABB box : state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs()) {
				mask.box(box);
			}
		}
		return mask;
	}

	private boolean any() {
		for (long word : bits) {
			if (word != 0L) {
				return true;
			}
		}
		return false;
	}

	private static boolean outside(Vector3fc p) {
		return Math.min(p.x(), Math.min(p.y(), p.z())) < -0.02F || Math.max(p.x(), Math.max(p.y(), p.z())) > 1.02F;
	}

	/** Marque les pixels juste sous une face. */
	private void surface(BakedQuad quad) {
		Vector3fc a = quad.position(0);
		Vector3fc b = quad.position(1);
		Vector3fc c = quad.position(2);
		Vector3fc d = quad.position(3);
		if (outside(a) || outside(b) || outside(c) || outside(d)) {
			int at = over.length;
			over = Arrays.copyOf(over, at + 12);
			for (int i = 0; i < 4; i++) {
				Vector3fc point = quad.position(i);
				over[at + i * 3] = point.x();
				over[at + i * 3 + 1] = point.y();
				over[at + i * 3 + 2] = point.z();
			}
		}
		Vector3f normal = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
		if (normal.lengthSquared() < 1.0e-10F) {
			return;
		}
		normal.normalize().mul(0.5F / SIZE);
		int nu = 1 + (int) Math.ceil(Math.max(a.distance(b), d.distance(c)) * SIZE * 2.0F);
		int nv = 1 + (int) Math.ceil(Math.max(a.distance(d), b.distance(c)) * SIZE * 2.0F);
		Vector3f left = new Vector3f();
		Vector3f right = new Vector3f();
		for (int i = 0; i < nu; i++) {
			float s = (i + 0.5F) / nu;
			a.lerp(b, s, left);
			d.lerp(c, s, right);
			for (int j = 0; j < nv; j++) {
				float t = (j + 0.5F) / nv;
				float x = left.x + (right.x - left.x) * t - normal.x;
				float y = left.y + (right.y - left.y) * t - normal.y;
				float z = left.z + (right.z - left.z) * t - normal.z;
				if (x >= 0.0F && y >= 0.0F && z >= 0.0F && x < 1.0F && y < 1.0F && z < 1.0F) {
					set((int) (x * SIZE), (int) (y * SIZE), (int) (z * SIZE));
				}
			}
		}
	}

	/** Remplit l'intérieur : tout ce que le vide ne peut pas atteindre depuis les bords du bloc. */
	private void fill() {
		int count = SIZE * SIZE * SIZE;
		boolean[] outside = new boolean[count];
		int[] stack = new int[count];
		int top = 0;
		for (int i = 0; i < count; i++) {
			int x = i & 15;
			int z = i >> 4 & 15;
			int y = i >> 8;
			if ((x == 0 || x == 15 || y == 0 || y == 15 || z == 0 || z == 15) && !get(x, y, z)) {
				outside[i] = true;
				stack[top++] = i;
			}
		}
		while (top > 0) {
			int i = stack[--top];
			for (Direction side : Direction.values()) {
				int x = (i & 15) + side.getStepX();
				int z = (i >> 4 & 15) + side.getStepZ();
				int y = (i >> 8) + side.getStepY();
				int next = y << 8 | z << 4 | x;
				if ((x & ~15) == 0 && (y & ~15) == 0 && (z & ~15) == 0 && !outside[next] && !get(x, y, z)) {
					outside[next] = true;
					stack[top++] = next;
				}
			}
		}
		for (int i = 0; i < count; i++) {
			if (!outside[i]) {
				set(i & 15, i >> 8, i >> 4 & 15);
			}
		}
	}

	private void box(AABB box) {
		for (int y = Math.max(0, (int) (box.minY * SIZE)); y < Math.min(SIZE, Math.ceil(box.maxY * SIZE)); y++) {
			for (int z = Math.max(0, (int) (box.minZ * SIZE)); z < Math.min(SIZE, Math.ceil(box.maxZ * SIZE)); z++) {
				for (int x = Math.max(0, (int) (box.minX * SIZE)); x < Math.min(SIZE, Math.ceil(box.maxX * SIZE)); x++) {
					set(x, y, z);
				}
			}
		}
	}
}
