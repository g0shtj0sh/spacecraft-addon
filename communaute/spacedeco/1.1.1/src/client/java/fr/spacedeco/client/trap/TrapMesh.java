package fr.spacedeco.client.trap;

import fr.spacedeco.SpaceDeco;
import fr.spacedeco.trap.TrapBlock;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * Le dessin d'une trappe, fabriqué par art/make_traps.py : les faces du bloc fermé et du cadre seul, case par case, et celles des
 * panneaux à chaque image de l'ouverture. Lu une fois, à la première trappe de ce modèle et de cette taille.
 */
final class TrapMesh {
	/** Pixels par bloc. */
	static final int P = 32;
	/** Un mur monte un rien plus haut que la dernière couche du dessus : sinon une fente laisserait voir au travers. */
	private static final float LIP = 0.22F;
	/** Matières : tout sauf le métal et le verre prend la peinture. */
	static final int METAL = 0, PLATE = 1, PANEL = 2, ACCENT = 3, GLASS = 4, RED = 5, GLOW = 6, LAMP = 7, MATTERS = 8;
	/** Une face peinte a des pixels lisses, où se pose la finition, et des reliefs, qui restent par-dessus. */
	private static final int SMOOTH = 8, RELIEF = 16;
	/** Textures d'une face : celle du modèle, l'anneau des trappes rondes, l'intérieur du passage, le flanc. */
	static final int STYLE = 0, RING = 1, SHAFT = 2, SIDE = 3;
	private static final int TOP = 0, NORTH = 1, SOUTH = 2, WEST = 3, EAST = 4, BAND = 5, CORE = 7;
	private static final Map<TrapBlock, TrapMesh> KNOWN = new ConcurrentHashMap<>();
	private static final TrapMesh EMPTY = new TrapMesh();

	/** Une face : douze coordonnées en pixels et huit points d'image ; la texture, la matière et l'ombre (en centièmes). */
	record Face(float[] at, float[] uv, int sprite, int matter, int shade, int color, @Nullable Skin skin) {
	}

	/** Où prendre la finition de peinture d'une face : les bords libres de sa case et ses huit points d'image. */
	record Skin(int free, float[] uv, boolean relief) {
	}

	/** Couleur des panneaux, leur clarté dans la texture, et celle du voyant. */
	int panelColor = 0xFFFFFF, panelShade = 255, lamp = 0xFFFFFF;
	/** Par case (z * taille + x) : la trappe fermée, puis le cadre seul. */
	List<List<Face>> closed = List.of(), frame = List.of();
	/** Les panneaux, de la première image (fermée) à la dernière avant l'ouverture complète. */
	List<List<Face>> images = List.of();

	private TrapMesh() {
	}

	static TrapMesh of(TrapBlock block) {
		return KNOWN.computeIfAbsent(block, TrapMesh::read);
	}

	private static TrapMesh read(TrapBlock block) {
		String path = "/assets/spacedeco/trap/" + block.style.getSerializedName() + "_" + block.size + ".bin";
		try (InputStream stream = TrapMesh.class.getResourceAsStream(path)) {
			if (stream == null) {
				throw new IOException("fichier absent");
			}
			return new TrapMesh().read(new DataInputStream(new BufferedInputStream(stream)));
		} catch (IOException | RuntimeException e) {
			SpaceDeco.LOGGER.error("Dessin de trappe illisible : {}", path, e);
			return EMPTY;
		}
	}

	private TrapMesh read(DataInputStream in) throws IOException {
		int size = in.readUnsignedByte(), count = in.readUnsignedByte();
		in.readUnsignedByte();
		panelColor = rgb(in);
		panelShade = in.readUnsignedByte();
		lamp = rgb(in);
		closed = cells(in, size);
		frame = cells(in, size);
		int[] palette = new int[in.readUnsignedByte()];
		for (int i = 0; i < palette.length; i++) {
			palette[i] = rgb(in);
		}
		images = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			images.add(faces(in, size, palette));
		}
		return this;
	}

	private static int rgb(DataInputStream in) throws IOException {
		return in.readUnsignedByte() << 16 | in.readUnsignedByte() << 8 | in.readUnsignedByte();
	}

	private static List<List<Face>> cells(DataInputStream in, int size) throws IOException {
		List<List<Face>> cells = new ArrayList<>(size * size);
		for (int i = 0; i < size * size; i++) {
			cells.add(faces(in, size, null));
		}
		return cells;
	}

	private static List<Face> faces(DataInputStream in, int size, int[] palette) throws IOException {
		int count = in.readUnsignedShort();
		List<Face> out = new ArrayList<>(count * 2);
		for (int i = 0; i < count; i++) {
			int kind = in.readUnsignedByte(), x = in.readUnsignedByte(), y = in.readUnsignedByte(), w = in.readUnsignedByte(), h = in.readUnsignedByte();
			int low = in.readByte(), high = in.readByte(), marks = in.readUnsignedByte(), matter = marks & 7;
			boolean through = kind >= 8;
			kind &= 7;
			int color = 0xFFFFFF, dx = 0, dy = 0;
			if (palette != null) {
				color = palette[in.readUnsignedByte()];
				dx = in.readByte();
				dy = in.readByte();
			}
			float side = size * P;
			if (kind == CORE) {
				// La plaque du milieu : on ne la voit que dans une fente, à la place du ciel.
				flat(out, x, y, x + w, y + h, high, new float[] {0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F}, SHAFT, METAL, 0xFFFFFF, null);
				continue;
			}
			if (kind == TOP && (marks & SMOOTH) != 0) {
				skinned(out, x, y, x + w, y + h, high + low * 0.03F, dx, dy, size, matter, color, (marks & RELIEF) != 0);
				continue;
			}
			if (kind == TOP || kind == BAND) {
				// Une couche posée sur une autre est un rien plus haute : elles ne se mélangent pas.
				float top = high + (kind == TOP ? low * 0.03F : 0.1F);
				float x1 = x + w, y1 = y + h;
				flat(out, x, y, x1, y1, top, new float[] {x / side, y / side, x / side, y1 / side, x1 / side, y1 / side, x1 / side, y / side},
					kind == BAND ? RING : STYLE, matter, color, null);
				continue;
			}
			float ax, ay, bx, by, u0, v0, u1, v1;
			switch (kind) {
				case NORTH -> { ax = x + w; ay = y; bx = x; by = y; u0 = x + w; v0 = y; u1 = x; v1 = y + 1; }
				case SOUTH -> { ax = x; ay = y + 1; bx = x + w; by = y + 1; u0 = x; v0 = y; u1 = x + w; v1 = y + 1; }
				case WEST -> { ax = x; ay = y; bx = x; by = y + w; u0 = x; v0 = y; u1 = x + 1; v1 = y + w; }
				case EAST -> { ax = x + 1; ay = y + w; bx = x + 1; by = y; u0 = x; v0 = y + w; u1 = x + 1; v1 = y; }
				default -> throw new IOException("face inconnue : " + kind);
			}
			int shade = Math.abs(by - ay) < Math.abs(bx - ax) ? 80 : 60;
			if (through) {
				float length = Math.min(1, (Math.abs(bx - ax) + Math.abs(by - ay)) / P);
				out.add(new Face(wall(ax, ay, bx, by, P - high - LIP, high + LIP), new float[] {0, 0, 0, 1, length, 1, length, 0}, SHAFT, METAL, shade, 0xFFFFFF, null));
				continue;
			}
			float[] uv = kind == NORTH || kind == SOUTH
				? new float[] {u0 / side, v0 / side, u0 / side, v1 / side, u1 / side, v1 / side, u1 / side, v0 / side}
				: new float[] {u0 / side, v0 / side, u1 / side, v0 / side, u1 / side, v1 / side, u0 / side, v1 / side};
			out.add(new Face(wall(ax, ay, bx, by, low, high + LIP), uv, STYLE, matter, shade, color, null));
			out.add(new Face(wall(ax, ay, bx, by, P - high - LIP, P - low), uv, STYLE, matter, shade, color, null));
		}
		return out;
	}

	/** Une face à plat, dessus et dessous. */
	private static void flat(List<Face> out, float x0, float y0, float x1, float y1, float top, float[] uv, int sprite, int matter, int color,
		@Nullable Skin skin) {
		out.add(new Face(new float[] {x0, top, y0, x0, top, y1, x1, top, y1, x1, top, y0}, uv, sprite, matter, 100, color, skin));
		float under = P - top;
		out.add(new Face(new float[] {x1, under, y0, x1, under, y1, x0, under, y1, x0, under, y0}, turned(uv), sprite, matter, 50, color,
			skin == null ? null : new Skin(skin.free, turned(skin.uv), skin.relief)));
	}

	/** Les mêmes points, dans l'ordre du dessous. */
	private static float[] turned(float[] uv) {
		return new float[] {uv[6], uv[7], uv[4], uv[5], uv[2], uv[3], uv[0], uv[1]};
	}

	/** Une face qui prend la finition : coupée là où sa pièce change de case une fois fermée, car chaque case a son morceau de texture. */
	private static void skinned(List<Face> out, float x0, float y0, float x1, float y1, float top, int dx, int dy, int size, int matter, int color,
		boolean relief) {
		float side = size * P;
		for (int row = 0; row < size; row++) {
			float a = row == 0 ? y0 : Math.max(y0, row * P + dy), b = row == size - 1 ? y1 : Math.min(y1, (row + 1) * P + dy);
			for (int column = 0; b > a && column < size; column++) {
				float c = column == 0 ? x0 : Math.max(x0, column * P + dx), d = column == size - 1 ? x1 : Math.min(x1, (column + 1) * P + dx);
				if (d <= c) {
					continue;
				}
				int free = TrapSkins.free(column, row, size);
				boolean left = column == 0, right = column == size - 1, up = row == 0, down = row == size - 1;
				float u0 = TrapSkins.point((c - dx) / P - column, column, left, right), u1 = TrapSkins.point((d - dx) / P - column, column, left, right);
				float v0 = TrapSkins.point((a - dy) / P - row, row, up, down), v1 = TrapSkins.point((b - dy) / P - row, row, up, down);
				flat(out, c, a, d, b, top, new float[] {c / side, a / side, c / side, b / side, d / side, b / side, d / side, a / side}, STYLE, matter, color,
					new Skin(free, new float[] {u0, v0, u0, v1, u1, v1, u1, v0}, relief));
			}
		}
	}

	private static float[] wall(float ax, float ay, float bx, float by, float low, float high) {
		return new float[] {ax, high, ay, ax, low, ay, bx, low, by, bx, high, by};
	}

	/** Le flanc de la case (x, z) sur un bord de la trappe : 0 nord, 1 sud, 2 ouest, 3 est. */
	static Face side(int x, int z, int edge, int size) {
		float x0 = x * P, z0 = z * P, x1 = x0 + P, z1 = z0 + P;
		float[] at = switch (edge) {
			case 0 -> wall(x1, z0, x0, z0, 0, P);
			case 1 -> wall(x0, z1, x1, z1, 0, P);
			case 2 -> wall(x0, z0, x0, z1, 0, P);
			default -> wall(x1, z1, x1, z0, 0, P);
		};
		// Le rang de la case le long du bord, de gauche à droite pour qui regarde le flanc.
		int rank = edge == 0 ? size - 1 - x : edge == 1 ? x : edge == 2 ? z : size - 1 - z;
		boolean left = rank == 0, right = rank == size - 1;
		float u0 = TrapSkins.point(0, rank, left, right), u1 = TrapSkins.point(1, rank, left, right);
		Skin skin = new Skin(TrapSkins.free(rank, 0, size) | TrapSkins.BOTTOM, new float[] {u0, 0, u0, 0.5F, u1, 0.5F, u1, 0}, false);
		return new Face(at, new float[] {0, 0, 0, 1, 1, 1, 1, 0}, SIDE, PLATE, edge < 2 ? 80 : 60, 0xFFFFFF, skin);
	}
}
