package fr.spacecraftsuit.client.model;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Construit une pièce à partir de pavés, comme dans Blockbench : coin, taille, matière.
 * Repère des modèles Minecraft : y vers le bas, l'avant du joueur est en -z, sa droite en -x.
 */
final class PieceBuilder {
	private final SuitAtlas atlas;
	private final boolean mirrored;
	private final List<Quad> fixed = new ArrayList<>();
	private final List<Quad> moving = new ArrayList<>();
	private final List<Quad> flames = new ArrayList<>();
	private final List<Quad> nano = new ArrayList<>();
	private List<Quad> target = fixed;
	private Matrix4f transform;

	PieceBuilder(SuitAtlas atlas, boolean mirrored) {
		this.atlas = atlas;
		this.mirrored = mirrored;
	}

	/** Les pavés suivants bougent avec la visière. */
	PieceBuilder moving() {
		target = moving;
		return this;
	}

	/** Les pavés suivants se replient plaque par plaque vers l'oreille au lieu de basculer. */
	PieceBuilder nano() {
		target = nano;
		return this;
	}

	/** Incline les pavés suivants autour d'un point ; angles en degrés. */
	PieceBuilder tilt(float px, float py, float pz, float rx, float ry, float rz) {
		transform = new Matrix4f().translate(px, py, pz)
			.rotateZYX((float) Math.toRadians(rz), (float) Math.toRadians(ry), (float) Math.toRadians(rx))
			.translate(-px, -py, -pz);
		return this;
	}

	/** Flammes sous deux tuyères symétriques ; (x, y, z) est le coin haut de celle de droite. */
	PieceBuilder flames(float x, float y, float z, float w, float d) {
		target = flames;
		pair(Material.FLAME, x, y, z, w, 5.0F, d);
		pair(Material.FLAME, x + w * 0.22F, y, z + d * 0.22F, w * 0.56F, 8.0F, d * 0.56F);
		target = fixed;
		return this;
	}

	/** Disque à huit pans, vu de face ou de dos ; (cx, cy) est son centre. */
	PieceBuilder disc(Material material, float cx, float cy, float z, float radius, float depth) {
		float half = radius * 0.4142F;
		for (int i = 0; i < 4; i++) {
			// Un cheveu d'écart entre les barres : au même niveau, leurs faces scintilleraient.
			float grow = i * 0.012F;
			tilt(cx, cy, 0, 0, 0, i * 45);
			box(material, cx - radius, cy - half, z - grow, radius * 2, half * 2, depth + grow * 2);
		}
		return straight();
	}

	PieceBuilder straight() {
		transform = null;
		return this;
	}

	/** Le même pavé des deux côtés du corps. */
	PieceBuilder pair(Material material, float x, float y, float z, float w, float h, float d) {
		return box(material, x, y, z, w, h, d).box(material, -x - w, y, z, w, h, d);
	}

	PieceBuilder box(Material material, float x, float y, float z, float w, float h, float d) {
		Direction only = material == Material.GLASS ? outward(x + w / 2, y + h / 2, z + d / 2, w, h, d) : null;
		for (Direction side : Direction.values()) {
			if (only == null || only == side) {
				face(material, side, x, y, z, x + w, y + h, z + d);
			}
		}
		return this;
	}

	/** Une vitre n'a qu'une face, celle du dehors : deux faces transparentes superposées doubleraient la teinte. */
	private static Direction outward(float cx, float cy, float cz, float w, float h, float d) {
		if (w <= h && w <= d) {
			return cx < 0 ? Direction.WEST : Direction.EAST;
		}
		if (h <= w && h <= d) {
			return cy < -4 ? Direction.DOWN : Direction.UP;
		}
		return cz < 0 ? Direction.NORTH : Direction.SOUTH;
	}

	private void face(Material material, Direction side, float x0, float y0, float z0, float x1, float y1, float z1) {
		float w = x1 - x0;
		float h = y1 - y0;
		float d = z1 - z0;
		// Coins dans l'ordre haut-gauche, haut-droite, bas-droite, bas-gauche, vus du dehors.
		float[][] c = switch (side) {
			case NORTH -> new float[][]{{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}};
			case SOUTH -> new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
			case WEST -> new float[][]{{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}};
			case EAST -> new float[][]{{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}};
			case DOWN -> new float[][]{{x1, y0, z1}, {x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}};
			case UP -> new float[][]{{x1, y1, z0}, {x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}};
		};
		boolean sideways = side.getAxis() == Direction.Axis.X;
		boolean flat = side.getAxis() == Direction.Axis.Y;
		float[] uv = atlas.paint(material, sideways ? d : w, flat ? d : h, side == Direction.UP);
		Vector3f normal = new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ());
		Vector3f[] corners = new Vector3f[4];
		for (int i = 0; i < 4; i++) {
			corners[i] = new Vector3f(c[i][0], c[i][1], c[i][2]);
			if (transform != null) {
				transform.transformPosition(corners[i]);
			}
		}
		if (transform != null) {
			transform.transformDirection(normal);
		}
		float[] us = {uv[0], uv[2], uv[2], uv[0]};
		float[] vs = {uv[1], uv[1], uv[3], uv[3]};
		if (mirrored) {
			// Le miroir inverse le sens des faces : on inverse aussi l'ordre des coins.
			// Le léger décalage en z évite que les jambes gauche et droite scintillent là où elles se touchent.
			Vector3f[] flipped = new Vector3f[4];
			for (int i = 0; i < 4; i++) {
				Vector3f p = corners[3 - i];
				flipped[i] = new Vector3f(-p.x, p.y, p.z * 1.008F);
			}
			corners = flipped;
			normal.x = -normal.x;
			us = new float[]{us[3], us[2], us[1], us[0]};
			vs = new float[]{vs[3], vs[2], vs[1], vs[0]};
		}
		target.add(new Quad(corners, us, vs, normal, material));
	}

	PieceModel build() {
		return new PieceModel(List.copyOf(fixed), List.copyOf(moving), List.copyOf(flames), List.copyOf(nano));
	}
}
