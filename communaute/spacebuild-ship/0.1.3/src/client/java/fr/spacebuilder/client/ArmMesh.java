package fr.spacebuilder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Une suite de boîtes texturées, en pixels (16 = un bloc), posées dans le repère courant. */
final class ArmMesh {
	static final int AMBER = 0, STEEL = 1, DARK = 2, HAZARD = 3, CHROME = 4, JOINT = 5, CABLE = 6, GLOW = 7;
	private static final float PX = 1.0F / 16.0F;

	private record Quad(float[] at, float u0, float v0, float u1, float v1, Vector3f normal, int color) {
	}

	private final List<Quad> quads = new ArrayList<>();

	boolean isEmpty() {
		return quads.isEmpty();
	}

	void box(Matrix4f frame, double x0, double y0, double z0, double x1, double y1, double z1, int tile, int color) {
		float a = (float) x0 * PX, b = (float) y0 * PX, c = (float) z0 * PX, d = (float) x1 * PX, e = (float) y1 * PX, f = (float) z1 * PX;
		float w = (float) (x1 - x0), h = (float) (y1 - y0), l = (float) (z1 - z0);
		face(frame, tile, color, w, h, 0, 0, -1, d, e, c, a, e, c, a, b, c, d, b, c);
		face(frame, tile, color, w, h, 0, 0, 1, a, e, f, d, e, f, d, b, f, a, b, f);
		face(frame, tile, color, l, h, -1, 0, 0, a, e, c, a, e, f, a, b, f, a, b, c);
		face(frame, tile, color, l, h, 1, 0, 0, d, e, f, d, e, c, d, b, c, d, b, f);
		face(frame, tile, color, w, l, 0, 1, 0, a, e, c, d, e, c, d, e, f, a, e, f);
		face(frame, tile, color, w, l, 0, -1, 0, a, b, f, d, b, f, d, b, c, a, b, c);
	}

	private void face(Matrix4f frame, int tile, int color, float w, float h, float nx, float ny, float nz, float... p) {
		float[] at = new float[12];
		Vector3f v = new Vector3f();
		for (int i = 0; i < 4; i++) {
			frame.transformPosition(v.set(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]));
			at[i * 3] = v.x;
			at[i * 3 + 1] = v.y;
			at[i * 3 + 2] = v.z;
		}
		float u = (tile % 4) * 0.25F, t = (tile / 4) * 0.25F;
		// Les petites faces montrent le centre de la matière, les grandes la montrent entière.
		float du = Math.min(16.0F, Math.max(1.0F, w)) / 64.0F, dv = Math.min(16.0F, Math.max(1.0F, h)) / 64.0F;
		float u0 = tile == JOINT ? u : u + (0.25F - du) * 0.5F, v0 = tile == JOINT ? t : t + (0.25F - dv) * 0.5F;
		quads.add(new Quad(at, u0, v0, tile == JOINT ? u + 0.25F : u0 + du, tile == JOINT ? t + 0.25F : v0 + dv,
			frame.transformDirection(new Vector3f(nx, ny, nz)).normalize(), color));
	}

	void emit(PoseStack.Pose pose, VertexConsumer buffer, int light) {
		for (Quad q : quads) {
			vertex(pose, buffer, q, 0, q.u0, q.v0, light);
			vertex(pose, buffer, q, 1, q.u1, q.v0, light);
			vertex(pose, buffer, q, 2, q.u1, q.v1, light);
			vertex(pose, buffer, q, 3, q.u0, q.v1, light);
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Quad q, int i, float u, float v, int light) {
		buffer.addVertex(pose, q.at[i * 3], q.at[i * 3 + 1], q.at[i * 3 + 2]).setColor(q.color).setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, q.normal.x, q.normal.y, q.normal.z);
	}
}
