package fr.spacedeco.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.ship.math.ShipTransform;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/** Dessine des rectangles à plat sur un voile, un peu décalés vers la caméra. */
final class VeilPainter {
	private final PoseStack.Pose matrix;
	private final VertexConsumer buffer;
	private final Direction.Axis axis;
	private final @Nullable ShipTransform pose;
	private final Vec3 camera;
	private final double w;
	private final Vector3d point = new Vector3d();

	VeilPainter(PoseStack.Pose matrix, VertexConsumer buffer, FieldPanels.Panel panel, @Nullable ShipTransform pose, Vec3 camera, Vec3 eye, double lift) {
		this.matrix = matrix;
		this.buffer = buffer;
		this.axis = panel.axis();
		this.pose = pose;
		this.camera = camera;
		this.w = panel.plane + (eye.get(axis) > panel.plane ? lift : -lift);
	}

	private VertexConsumer vertex(double u, double v) {
		double x = axis == Direction.Axis.X ? w : u;
		double y = axis == Direction.Axis.Y ? w : v;
		double z = axis == Direction.Axis.Z ? w : axis == Direction.Axis.X ? u : v;
		if (pose != null) {
			pose.localToWorld(x, y, z, point);
			x = point.x;
			y = point.y;
			z = point.z;
		}
		return buffer.addVertex(matrix, (float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z));
	}

	void rect(double u0, double v0, double u1, double v1, int color) {
		vertex(u0, v0).setColor(color);
		vertex(u1, v0).setColor(color);
		vertex(u1, v1).setColor(color);
		vertex(u0, v1).setColor(color);
	}

	/** Le même avec une image : (s, t) est son décalage, {@code scale} sa taille par bloc. */
	void image(int u0, int v0, int u1, int v1, float s, float t, float scale, int color) {
		float s0 = Math.floorMod(u0, 16) * scale + s;
		float t0 = Math.floorMod(v0, 16) * scale + t;
		float s1 = s0 + (u1 - u0) * scale;
		float t1 = t0 + (v1 - v0) * scale;
		vertex(u0, v0).setUv(s0, t0).setColor(color);
		vertex(u1, v0).setUv(s1, t0).setColor(color);
		vertex(u1, v1).setUv(s1, t1).setColor(color);
		vertex(u0, v1).setUv(s0, t1).setColor(color);
	}

	/** Du bleu clair au blanc : plus c'est fort, plus c'est blanc. */
	static int light(double glow) {
		double g = Math.min(glow, 0.9);
		double white = g * g;
		return (int) (g * 235.0) << 24 | (int) (72 + 160 * white) << 16 | (int) (200 + 50 * white) << 8 | 255;
	}
}
