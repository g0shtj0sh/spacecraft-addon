package com.spacecraftmobs.client.fast;

import com.geckolib.cache.model.GeoBone;
import com.geckolib.cache.model.GeoQuad;
import com.geckolib.cache.model.GeoVertex;
import com.geckolib.cache.model.cuboid.CuboidGeoBone;
import com.geckolib.cache.model.cuboid.GeoCube;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/**
 * Os GeckoLib dont les cubes sont calculés une fois pour toutes.
 * GeckoLib refait la rotation de chaque cube à chaque image ; or un cube ne bouge pas par rapport à son os.
 * Le dessin est le même, en évitant aussi les faces vides, les faces qui tournent le dos à la caméra et,
 * pour la couche lumineuse, tout ce qui ne brille pas.
 */
public final class FastBone extends GeoBone {
	/** Une caméra doit être au moins à cette distance (blocs) derrière une face pour qu'on l'ignore : marge pour le balancement de la vue. */
	private static final float BACK_MARGIN = 0.25f;
	private static final int FLAT_X = 1, FLAT_Y = 2, FLAT_Z = 4, CULLABLE = 8;

	public enum Mode {
		/** Modèle normal, vu par la caméra. */
		MAIN,
		/** Modèle normal sans tri selon la caméra : ombres des shaders. */
		SHADOW,
		/** Couche lumineuse. */
		GLOW
	}

	private static Mode mode = Mode.SHADOW;

	/** Faces à plat : 4 sommets de (x, y, z, u, v), 3 valeurs de normale, puis les indicateurs. */
	private record Quads(float[] vertices, float[] normals, byte[] flags) {
		private static final Quads EMPTY = new Quads(new float[0], new float[0], new byte[0]);
	}

	private final Quads quads;
	private final Quads glow;
	private boolean glowBelow;

	private FastBone(@Nullable GeoBone parent, GeoBone source, GeoBone[] children, Quads quads, Quads glow) {
		super(parent, source.name(), children, source.locators(), source.pivotX(), source.pivotY(), source.pivotZ(), source.baseRotX(), source.baseRotY(), source.baseRotZ());

		this.quads = quads;
		this.glow = glow;
	}

	/** @param glowMap null : tout est considéré comme lumineux, comme le fait GeckoLib */
	static FastBone bake(@Nullable FastBone parent, GeoBone source, @Nullable AlphaMap alpha, @Nullable AlphaMap glowMap) {
		GeoBone[] children = new GeoBone[source.children().length];
		GeoCube[] cubes = source instanceof CuboidGeoBone cuboid ? cuboid.cubes : new GeoCube[0];
		FastBone bone = new FastBone(parent, source, children, quads(cubes, alpha, null), quads(cubes, alpha, glowMap == null ? new AlphaMap(0, 0, new boolean[0]) : glowMap));
		bone.glowBelow = bone.glow.flags.length > 0;

		for (int i = 0; i < children.length; i++) {
			FastBone child = bake(bone, source.children()[i], alpha, glowMap);
			children[i] = child;
			bone.glowBelow |= child.glowBelow;
		}

		return bone;
	}

	private static Quads quads(GeoCube[] cubes, @Nullable AlphaMap alpha, @Nullable AlphaMap glowMap) {
		float[] vertices = new float[cubes.length * 6 * 20], normals = new float[cubes.length * 6 * 3];
		byte[] flags = new byte[cubes.length * 6];
		int count = 0;
		PoseStack poseStack = new PoseStack();

		for (GeoCube cube : cubes) {
			poseStack.pushPose();
			cube.translateToPivotPoint(poseStack);
			cube.rotate(poseStack);
			cube.translateAwayFromPivotPoint(poseStack);
			Matrix4f pose = poseStack.last().pose();
			Matrix3f normalPose = poseStack.last().normal();
			int cubeFlags = (cube.size().x() == 0 ? FLAT_X : 0) | (cube.size().y() == 0 ? FLAT_Y : 0) | (cube.size().z() == 0 ? FLAT_Z : 0);

			if (cubeFlags == 0 && alpha != null && isOpaqueOutward(cube, alpha))
				cubeFlags = CULLABLE;

			for (GeoQuad quad : cube.quads()) {
				if (quad == null || alpha != null && coverage(quad, alpha) == 0 || glowMap != null && glowMap.width() > 0 && coverage(quad, glowMap) == 0)
					continue;

				int v = count * 20;

				for (GeoVertex vertex : quad.vertices()) {
					Vector3f position = pose.transformPosition(new Vector3f(vertex.posX(), vertex.posY(), vertex.posZ()));
					vertices[v++] = position.x;
					vertices[v++] = position.y;
					vertices[v++] = position.z;
					vertices[v++] = vertex.texU();
					vertices[v++] = vertex.texV();
				}

				Vector3f normal = normalPose.transform(quad.normalVec());
				normals[count * 3] = normal.x;
				normals[count * 3 + 1] = normal.y;
				normals[count * 3 + 2] = normal.z;
				flags[count++] = (byte)cubeFlags;
			}

			poseStack.popPose();
		}

		return count == 0 ? Quads.EMPTY : new Quads(Arrays.copyOf(vertices, count * 20), Arrays.copyOf(normals, count * 3), Arrays.copyOf(flags, count));
	}

	/** Vrai si aucune face n'est trouée et si toutes les normales pointent vers l'extérieur : l'arrière ne peut pas se voir. */
	private static boolean isOpaqueOutward(GeoCube cube, AlphaMap alpha) {
		Vector3f center = new Vector3f();
		int corners = 0;

		for (GeoQuad quad : cube.quads()) {
			if (quad == null)
				continue;

			if (coverage(quad, alpha) != 1000)
				return false;

			for (GeoVertex vertex : quad.vertices()) {
				center.add(vertex.posX(), vertex.posY(), vertex.posZ());
				corners++;
			}
		}

		// Moins de 5 faces : le centre calculé peut être décalé, on reste prudent en testant une paire opposée ou rien.
		center.div(Math.max(1, corners));

		for (GeoQuad quad : cube.quads()) {
			if (quad == null)
				continue;

			GeoVertex a = quad.vertices()[0];

			if ((a.posX() - center.x) * quad.normalX() + (a.posY() - center.y) * quad.normalY() + (a.posZ() - center.z) * quad.normalZ() < -1e-4f)
				return false;
		}

		return true;
	}

	private static int coverage(GeoQuad quad, AlphaMap map) {
		float u0 = Float.MAX_VALUE, v0 = Float.MAX_VALUE, u1 = -Float.MAX_VALUE, v1 = -Float.MAX_VALUE;

		for (GeoVertex vertex : quad.vertices()) {
			u0 = Math.min(u0, vertex.texU());
			v0 = Math.min(v0, vertex.texV());
			u1 = Math.max(u1, vertex.texU());
			v1 = Math.max(v1, vertex.texV());
		}

		return map.coverage(u0, v0, u1, v1);
	}

	/** Dessine tout ce qui suit dans ce mode ; le rendu se fait sur un seul fil. */
	static void withMode(Mode newMode, Runnable task) {
		Mode old = mode;
		mode = newMode;

		try {
			task.run();
		}
		finally {
			mode = old;
		}
	}

	@Override
	public <R extends GeoRenderState> void positionAndRender(RenderPassInfo<R> info, VertexConsumer consumer, int light, int overlay, int color) {
		if (mode != Mode.GLOW || this.glowBelow)
			super.positionAndRender(info, consumer, light, overlay, color);
	}

	@Override
	public void renderChildren(RenderPassInfo<?> info, PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color) {
		if (this.frameSnapshot != null && this.frameSnapshot.areChildrenHidden())
			return;

		for (GeoBone child : this.children) {
			if (mode == Mode.GLOW && child instanceof FastBone fast && !fast.glowBelow)
				continue;

			// Os rangé à l'échelle 0 (poison du Pallastre entre deux attaques) : rien à dessiner.
			if (child.frameSnapshot != null && child.frameSnapshot.getScaleX() == 0 && child.frameSnapshot.getScaleZ() == 0)
				continue;

			poseStack.pushPose();
			RenderUtil.prepMatrixForBoneAndUpdateListeners(poseStack, child, info);
			child.render(info, poseStack, consumer, light, overlay, color);
			child.renderChildren(info, poseStack, consumer, light, overlay, color);
			poseStack.popPose();
		}
	}

	@Override
	public <R extends GeoRenderState> void render(RenderPassInfo<R> info, PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color) {
		Quads quads = mode == Mode.GLOW ? this.glow : this.quads;

		if (quads.flags.length == 0 || this.frameSnapshot != null && this.frameSnapshot.isHidden())
			return;

		Matrix4f m = poseStack.last().pose();
		Matrix3f n = poseStack.last().normal();
		boolean cull = mode != Mode.SHADOW;
		float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12(), m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
		float n00 = n.m00, n01 = n.m01, n02 = n.m02, n10 = n.m10, n11 = n.m11, n12 = n.m12, n20 = n.m20, n21 = n.m21, n22 = n.m22;
		float[] vertices = quads.vertices, normals = quads.normals;

		for (int q = 0; q < quads.flags.length; q++) {
			int flags = quads.flags[q], v = q * 20;
			float ax = normals[q * 3], ay = normals[q * 3 + 1], az = normals[q * 3 + 2];
			float nx = n00 * ax + n10 * ay + n20 * az, ny = n01 * ax + n11 * ay + n21 * az, nz = n02 * ax + n12 * ay + n22 * az;

			if ((flags & CULLABLE) != 0) {
				if (cull) {
					// La caméra est à l'origine : si elle est derrière le plan de la face, la face est cachée par son propre cube.
					float x = vertices[v], y = vertices[v + 1], z = vertices[v + 2];

					if (nx * (m00 * x + m10 * y + m20 * z + m30) + ny * (m01 * x + m11 * y + m21 * z + m31) + nz * (m02 * x + m12 * y + m22 * z + m32) > BACK_MARGIN)
						continue;
				}
			}
			else if (flags != 0) {
				// Même correction que GeckoLib pour les plans sans épaisseur
				if (nx < 0 && (flags & FLAT_X) != 0)
					nx = -nx;

				if (ny < 0 && (flags & FLAT_Y) != 0)
					ny = -ny;

				if (nz < 0 && (flags & FLAT_Z) != 0)
					nz = -nz;
			}

			for (int end = v + 20; v < end; v += 5) {
				float x = vertices[v], y = vertices[v + 1], z = vertices[v + 2];
				consumer.addVertex(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32,
						color, vertices[v + 3], vertices[v + 4], overlay, light, nx, ny, nz);
			}
		}
	}
}
