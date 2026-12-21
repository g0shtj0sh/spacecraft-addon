package fr.spacecraftsuit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.spacecraftsuit.client.model.Quad;
import java.util.List;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Ouverture façon nanotechnologie : chaque face est découpée en petites plaques qui rétrécissent, s'illuminent
 * et filent vers l'oreille, en commençant par le museau. La fermeture est le même film à l'envers.
 */
final class NanoFold {
	/** Largeur visée d'une plaque, en unités de modèle. */
	private static final float PLATE = 0.9F;
	/** Part de l'animation que dure le repli d'une seule plaque. */
	private static final float SOFTNESS = 0.22F;
	private static final float EAR_Y = -4.4F;
	private static final float EAR_Z = 1.9F;
	private static final float FARTHEST = 14.5F;

	private NanoFold() {
	}

	/** @param open 0 entièrement formé, 1 entièrement replié */
	static void emit(List<Quad> quads, SuitRender.Paint paint, float open, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay) {
		Vector3f[] plate = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
		float[] s = new float[4];
		float[] t = new float[4];
		int hot = ARGB.srgbLerp(0.35F, 0xFF000000 | paint.lights(), 0xFFFFFFFF);
		for (int q = 0; q < quads.size(); q++) {
			Quad quad = quads.get(q);
			Vector3f[] c = quad.corners();
			int columns = Math.max(1, Math.round(c[0].distance(c[1]) / PLATE));
			int rows = Math.max(1, Math.round(c[0].distance(c[3]) / PLATE));
			int color = paint.of(quad.material());
			for (int column = 0; column < columns; column++) {
				for (int row = 0; row < rows; row++) {
					float middleS = (column + 0.5F) / columns;
					float middleT = (row + 0.5F) / rows;
					Vector3f middle = at(c, middleS, middleT, plate[0]);
					float mx = middle.x;
					float my = middle.y;
					float mz = middle.z;
					float formed = formed(open, mx, my, mz, q * 31 + column * 7 + row * 13);
					if (formed <= 0.02F) {
						continue;
					}
					for (int i = 0; i < 4; i++) {
						s[i] = middleS + ((i == 1 || i == 2 ? 0.5F : -0.5F) * formed) / columns;
						t[i] = middleT + ((i >= 2 ? 0.5F : -0.5F) * formed) / rows;
						at(c, s[i], t[i], plate[i]);
					}
					// La plaque glisse vers l'oreille en se soulevant un peu de la surface.
					float loose = 1.0F - formed;
					float dy = (EAR_Y - my) * 0.22F * loose;
					float dz = (EAR_Z - mz) * 0.22F * loose;
					float lift = 0.9F * Mth.sin(Mth.PI * formed);
					float heat = Math.min(1.0F, loose * 1.6F);
					int plateColor = heat <= 0.0F ? color : ARGB.srgbLerp(heat, color, hot);
					int plateLight = heat > 0.15F || SuitRender.shines(quad) ? LightCoordsUtil.FULL_BRIGHT : light;
					Vector3f n = quad.normal();
					for (int i = 0; i < 4; i++) {
						float u = Mth.lerp(t[i], Mth.lerp(s[i], quad.us()[0], quad.us()[1]), Mth.lerp(s[i], quad.us()[3], quad.us()[2]));
						float v = Mth.lerp(t[i], Mth.lerp(s[i], quad.vs()[0], quad.vs()[1]), Mth.lerp(s[i], quad.vs()[3], quad.vs()[2]));
						buffer.addVertex(pose, (plate[i].x + n.x * lift) / 16.0F, (plate[i].y + dy + n.y * lift) / 16.0F, (plate[i].z + dz + n.z * lift) / 16.0F)
							.setColor(plateColor).setUv(u, v).setOverlay(overlay).setLight(plateLight).setNormal(pose, n.x, n.y, n.z);
					}
				}
			}
		}
	}

	/** 1 = plaque en place, 0 = disparue. Le museau part d'abord, l'oreille en dernier. */
	private static float formed(float open, float x, float y, float z, int seed) {
		float distance = Math.abs(z - EAR_Z) + Math.abs(y - EAR_Y) * 0.5F + (5.0F - Math.min(5.0F, Math.abs(x))) * 0.5F;
		int n = seed * 374761393;
		n = (n ^ n >>> 13) * 1274126177;
		float jitter = ((n >>> 16 & 255) / 255.0F - 0.5F) * 0.16F;
		float near = 1.0F - Mth.clamp(distance / FARTHEST + jitter, 0.0F, 1.0F);
		return Mth.clamp(1.0F - (open * (1.0F + SOFTNESS) - near) / SOFTNESS, 0.0F, 1.0F);
	}

	private static Vector3f at(Vector3f[] c, float s, float t, Vector3f into) {
		// Parallélogramme : deux côtés suffisent.
		return into.set(
			c[0].x + s * (c[1].x - c[0].x) + t * (c[3].x - c[0].x),
			c[0].y + s * (c[1].y - c[0].y) + t * (c[3].y - c[0].y),
			c[0].z + s * (c[1].z - c[0].z) + t * (c[3].z - c[0].z));
	}
}
