package fr.scaddons.smoothships;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/**
 * Au premier vaisseau vu : SpaceCraft dessine-t-il toujours comme notre programme le suppose ? On lui fait écrire un maillage avec
 * une pose, une lumière et des ombrages quelconques, et on compare à ce que la carte graphique calculera depuis la capture.
 * Au moindre écart, le mod se retire et le rendu d'origine reste.
 */
final class Controle implements VertexConsumer {
	private static final int CIEL = 7, BLOC = 5 << 4;
	private final long capture;
	private final Matrix4f pose;
	private final float[] ombrages;
	private final Vector3f p = new Vector3f();
	private int n;

	private Controle(long capture, Matrix4f pose, float[] ombrages) {
		this.capture = capture;
		this.pose = pose;
		this.ombrages = ombrages;
	}

	static void verifier(ShipLayerMesh maillage, long capture) {
		float[] ombrages = new float[ShipLayerMesh.SHADE_COUNT];
		for (int i = 0; i < ombrages.length; i++) ombrages[i] = 0.4F + 0.6F * i / ombrages.length;
		Matrix4f pose = new Matrix4f().translation(3, -20, 7).rotateXYZ(0.3F, 1.1F, -0.7F);
		Capture.emettre(maillage, pose, new Controle(capture, pose, ombrages), CIEL << 20 | BLOC, ombrages);
	}

	/**
	 * La même chose au premier vaisseau vu sous un pack de shaders : ce que le jeu et Iris écriraient dans cette pose et cette
	 * lumière, contre nos sommets fixes, nos couleurs et nos lumières.
	 */
	static void verifier(ShipLayerMesh maillage, Disposition pack, ByteBufferBuilder memoire, long fixes, int[] ordre) {
		float[] o = new float[ShipLayerMesh.SHADE_COUNT];
		for (int i = 0; i < o.length; i++) o[i] = 0.4F + 0.6F * i / o.length;
		int lumiere = CIEL << 20 | BLOC;
		Matrix4f pose = new Matrix4f().translation(3, -20, 7).rotateXYZ(0.3F, 1.1F, -0.7F);
		long t = MemoryUtil.nmemAllocChecked(ordre.length * 32L), lumieres = t + ordre.length * 16L;
		try (MeshData d = Capture.parIris(maillage, pose, memoire, lumiere, o)) {
			Habit.cuire(maillage, ordre, lumiere, o, t, lumieres);
			long de = MemoryUtil.memAddress(d.vertexBuffer());
			Vector3f p = new Vector3f();
			for (int i = 0; i < ordre.length * 4; i++) {
				long a = de + (ordre[i >> 2] * 4L + (i & 3)) * pack.sommet(), f = fixes + (long) i * pack.fixe();
				pose.transformPosition(p.set(MemoryUtil.memGetFloat(f), MemoryUtil.memGetFloat(f + 4), MemoryUtil.memGetFloat(f + 8)));
				if (p.distance(MemoryUtil.memGetFloat(a), MemoryUtil.memGetFloat(a + 4), MemoryUtil.memGetFloat(a + 8)) >= 0.001F
					|| MemoryUtil.memGetInt(a + pack.couleur()) != MemoryUtil.memGetInt(t + i * 4L)
					|| MemoryUtil.memGetInt(a + pack.lumiere()) != MemoryUtil.memGetInt(lumieres + i * 4L))
					throw new IllegalStateException("SpaceCraft does not draw its ships as expected with a shader pack (vertex " + i + ")");
			}
		} finally {
			MemoryUtil.nmemFree(t);
		}
	}

	@Override
	public void addVertex(float x, float y, float z, int couleur, float u, float v, int voile, int lumiere, float nx, float ny, float nz) {
		long o = capture + (long) n++ * Capture.SOMMET;
		pose.transformPosition(p.set(MemoryUtil.memGetFloat(o), MemoryUtil.memGetFloat(o + 4), MemoryUtil.memGetFloat(o + 8)));
		int garde = MemoryUtil.memGetInt(o + 12), haut = MemoryUtil.memGetShort(o + 26);
		float ombrage = ombrages[haut >> 8];
		boolean bon = p.distance(x, y, z) < 0.001F && u == MemoryUtil.memGetFloat(o + 16) && v == MemoryUtil.memGetFloat(o + 20)
			&& garde >>> 24 == couleur >>> 24;
		for (int i = 0; i < 3; i++) // rouge en bas dans la capture, bleu en bas dans la couleur du jeu
			bon &= Math.abs((garde >>> 8 * i & 255) * ombrage - (couleur >>> 16 - 8 * i & 255)) <= 1.01F;
		bon &= (lumiere & 65535) == Math.max(MemoryUtil.memGetShort(o + 24), BLOC);
		bon &= lumiere >>> 16 == (haut & 255) * CIEL / 15;
		if (!bon) throw new IllegalStateException("SpaceCraft does not draw its ships as expected (vertex " + (n - 1) + ")");
	}

	@Override public VertexConsumer addVertex(float x, float y, float z) { throw Capture.inconnu(); }
	@Override public VertexConsumer setColor(int r, int g, int b, int a) { throw Capture.inconnu(); }
	@Override public VertexConsumer setColor(int couleur) { throw Capture.inconnu(); }
	@Override public VertexConsumer setUv(float u, float v) { throw Capture.inconnu(); }
	@Override public VertexConsumer setUv1(int u, int v) { throw Capture.inconnu(); }
	@Override public VertexConsumer setUv2(int u, int v) { throw Capture.inconnu(); }
	@Override public VertexConsumer setNormal(float x, float y, float z) { throw Capture.inconnu(); }
	@Override public VertexConsumer setLineWidth(float l) { throw Capture.inconnu(); }
}
