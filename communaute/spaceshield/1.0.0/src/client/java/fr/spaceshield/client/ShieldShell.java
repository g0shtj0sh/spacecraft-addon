package fr.spaceshield.client;

import com.spacecraft.ship.storage.ShipBlockStorage;
import java.util.BitSet;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/**
 * La forme du bouclier : tous les blocs du vaisseau gonflés d'un bloc, dont on ne garde que les faces vues du dehors. Elle est
 * calculée à l'écart de l'affichage, et seulement quand le vaisseau a changé.
 */
final class ShieldShell {
	/** Au-delà de ce nombre de cases, on ne cherche plus les creux fermés. */
	private static final int MAX_CELLS = 24_000_000;
	/** Les six faces : l'axe de leur normale et son sens. */
	static final int[] AXIS = {0, 0, 1, 1, 2, 2}, SIGN = {-1, 1, -1, 1, -1, 1};

	/** Le coin bas de chaque face, dans le repère du vaisseau, et son côté (0 à 5). */
	final short[] x, y, z;
	final byte[] side;
	/** La coque arrondie : les quatre sommets de chaque face, leur place et leur normale. */
	int[] corner;
	float[] px, py, pz, nx, ny, nz;
	/** Le coin de l'image de chaque face, au premier étage. */
	float[] u, v;
	/** Son milieu et son rayon. */
	double cx, cy, cz, radius;

	private ShieldShell(int count) {
		x = new short[count];
		y = new short[count];
		z = new short[count];
		side = new byte[count];
	}

	int size() {
		return side.length;
	}

	/** Une copie des cases pleines, prise sur le fil d'affichage. */
	record Cells(int x0, int y0, int z0, int w, int h, int d, int[] full) {
		static @Nullable Cells read(ShipBlockStorage storage) {
			BoundingBox box = storage.bounds();
			if (box == null) {
				return null;
			}
			// Deux cases de marge : le bloc de bouclier, puis le vide qui l'entoure.
			int x0 = box.minX() - 2, y0 = box.minY() - 2, z0 = box.minZ() - 2;
			int w = box.getXSpan() + 4, h = box.getYSpan() + 4, d = box.getZSpan() + 4;
			if ((long) w * h * d > MAX_CELLS) {
				return null;
			}
			int[] full = new int[storage.blockCount() + 64];
			int[] count = {0};
			storage.forEachBlock((x, y, z, state) -> {
				if (count[0] < full.length) {
					full[count[0]++] = ((y - y0) * d + z - z0) * w + x - x0;
				}
			});
			return new Cells(x0, y0, z0, w, h, d, java.util.Arrays.copyOf(full, count[0]));
		}
	}

	static ShieldShell build(Cells cells) {
		int w = cells.w, h = cells.h, d = cells.d, layer = w * d, volume = layer * h;
		BitSet solid = new BitSet(volume);
		for (int cell : cells.full) {
			for (int dy = -layer; dy <= layer; dy += layer) {
				for (int dz = -w; dz <= w; dz += w) {
					solid.set(cell + dy + dz - 1, cell + dy + dz + 2);
				}
			}
		}
		// Le dehors, de proche en proche depuis un coin vide.
		int[] step = {-1, 1, -layer, layer, -w, w};
		BitSet outside = new BitSet(volume);
		int[] queue = new int[4096];
		int head = 0, tail = 0;
		outside.set(0);
		queue[tail++] = 0;
		int faces = 0;
		while (head != tail) {
			int cell = queue[head++ & queue.length - 1];
			int cx = cell % w, cz = cell / w % d, cy = cell / layer;
			for (int i = 0; i < 6; i++) {
				int at = AXIS[i] == 0 ? cx : AXIS[i] == 1 ? cy : cz, end = AXIS[i] == 0 ? w : AXIS[i] == 1 ? h : d;
				if (at + SIGN[i] < 0 || at + SIGN[i] >= end) {
					continue;
				}
				int next = cell + step[i];
				if (solid.get(next)) {
					faces++;
				} else if (!outside.get(next)) {
					outside.set(next);
					if (tail - head == queue.length) {
						int[] wider = new int[queue.length * 2];
						for (int k = 0; k < queue.length; k++) {
							wider[k] = queue[head + k & queue.length - 1];
						}
						head = 0;
						tail = queue.length;
						queue = wider;
					}
					queue[tail++ & queue.length - 1] = next;
				}
			}
		}
		ShieldShell shell = new ShieldShell(faces);
		int n = 0;
		for (int cell = solid.nextSetBit(0); cell >= 0; cell = solid.nextSetBit(cell + 1)) {
			for (int i = 0; i < 6; i++) {
				if (outside.get(cell + step[i])) {
					shell.x[n] = (short) (cell % w + cells.x0);
					shell.y[n] = (short) (cell / layer + cells.y0);
					shell.z[n] = (short) (cell / w % d + cells.z0);
					shell.side[n++] = (byte) i;
				}
			}
		}
		shell.round();
		return shell;
	}

	/** Fond les marches : chaque sommet glisse vers ses voisins, sans s'éloigner de plus de trois quarts de bloc. */
	private void round() {
		int faces = size();
		var ids = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap(faces * 2);
		ids.defaultReturnValue(-1);
		corner = new int[faces * 4];
		float[][] at = {new float[faces * 4], new float[faces * 4], new float[faces * 4]};
		int count = 0;
		for (int i = 0; i < faces; i++) {
			int axis = AXIS[side[i]], level = (SIGN[side[i]] + 1) / 2;
			for (int c = 0; c < 4; c++) {
				int a = c == 1 || c == 2 ? 1 : 0, b = c >= 2 ? 1 : 0;
				int cx = x[i] + (axis == 0 ? level : a), cy = y[i] + (axis == 1 ? level : b), cz = z[i] + (axis == 0 ? a : axis == 1 ? b : level);
				long key = (cx & 0xFFFFFL) << 40 | (cy & 0xFFFFFL) << 20 | cz & 0xFFFFFL;
				int id = ids.get(key);
				if (id < 0) {
					id = count++;
					ids.put(key, id);
					at[0][id] = cx;
					at[1][id] = cy;
					at[2][id] = cz;
				}
				corner[i * 4 + c] = id;
			}
		}
		float[][] from = {java.util.Arrays.copyOf(at[0], count), java.util.Arrays.copyOf(at[1], count), java.util.Arrays.copyOf(at[2], count)};
		float[][] sum = new float[3][count];
		int[] near = new int[count];
		for (int pass = 0; pass < 7; pass++) {
			java.util.Arrays.fill(near, 0);
			for (float[] one : sum) {
				java.util.Arrays.fill(one, 0);
			}
			for (int i = 0; i < corner.length; i++) {
				int me = corner[i], next = corner[(i & ~3) + (i + 1 & 3)];
				for (int k = 0; k < 3; k++) {
					sum[k][me] += at[k][next];
					sum[k][next] += at[k][me];
				}
				near[me]++;
				near[next]++;
			}
			for (int k = 0; k < 3; k++) {
				for (int v = 0; v < count; v++) {
					float to = at[k][v] + (sum[k][v] / near[v] - at[k][v]) * 0.6F;
					at[k][v] = Math.max(from[k][v] - 0.75F, Math.min(from[k][v] + 0.75F, to));
				}
			}
		}
		float[][] normal = new float[3][count];
		for (int i = 0; i < faces; i++) {
			int a = corner[i * 4], b = corner[i * 4 + 1], c = corner[i * 4 + 2], d = corner[i * 4 + 3];
			float ux = at[0][c] - at[0][a], uy = at[1][c] - at[1][a], uz = at[2][c] - at[2][a];
			float vx = at[0][d] - at[0][b], vy = at[1][d] - at[1][b], vz = at[2][d] - at[2][b];
			float[] n = {uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx};
			float out = n[AXIS[side[i]]] * SIGN[side[i]] < 0 ? -1 : 1;
			for (int c4 = 0; c4 < 4; c4++) {
				for (int k = 0; k < 3; k++) {
					normal[k][corner[i * 4 + c4]] += n[k] * out;
				}
			}
		}
		for (int v = 0; v < count; v++) {
			float length = (float) Math.sqrt(normal[0][v] * normal[0][v] + normal[1][v] * normal[1][v] + normal[2][v] * normal[2][v]);
			for (int k = 0; k < 3; k++) {
				normal[k][v] /= Math.max(1.0E-4F, length);
				at[k][v] += normal[k][v] * 0.12F;
			}
		}
		px = java.util.Arrays.copyOf(at[0], count);
		py = java.util.Arrays.copyOf(at[1], count);
		pz = java.util.Arrays.copyOf(at[2], count);
		nx = normal[0];
		ny = normal[1];
		nz = normal[2];
		u = new float[faces];
		v = new float[faces];
		for (int i = 0; i < faces; i++) {
			int axis = AXIS[side[i]];
			u[i] = Math.floorMod(axis == 0 ? z[i] : x[i], 4) / 4F;
			v[i] = (4 - Math.floorMod(axis == 1 ? z[i] : y[i], 4)) / 20F;
		}
		float[] low = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, high = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (int k = 0; k < 3; k++) {
			for (int n = 0; n < count; n++) {
				low[k] = Math.min(low[k], at[k][n]);
				high[k] = Math.max(high[k], at[k][n]);
			}
		}
		cx = (low[0] + high[0]) / 2;
		cy = (low[1] + high[1]) / 2;
		cz = (low[2] + high[2]) / 2;
		radius = Math.sqrt(Math.pow(high[0] - low[0], 2) + Math.pow(high[1] - low[1], 2) + Math.pow(high[2] - low[2], 2)) / 2;
	}
}
