package fr.scaddons.smoothships;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import java.util.Arrays;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Reçoit une seule fois les sommets que SpaceCraft écrit lui-même (ShipLayerMesh.emit) et les range au format BLOCK du jeu, plus
 * le rang d'ombrage de leur face. Appelé avec une pose neutre, un ciel plein, aucun bloc lumineux et aucun ombrage : il ne reste
 * que ce qui appartient au vaisseau, tout le reste est appliqué ensuite par la carte graphique (core/ship.vsh).
 */
public final class Capture implements VertexConsumer {
	static final int SOMMET = 28;
	private static final int CIEL_PLEIN = 15 << 20;
	private static final Matrix4f SUR_PLACE = new Matrix4f();
	private static final float[] SANS_OMBRAGE = new float[ShipLayerMesh.SHADE_COUNT];
	static { Arrays.fill(SANS_OMBRAGE, 1); }
	/** Où écrire pendant notre propre appel à emit, que le mixin laisse alors passer ; null le reste du temps. */
	public static VertexConsumer vers;

	private final long debut;
	private final int sommets;
	private final byte[] rangs;
	private int ecrits;

	private Capture(long debut, int sommets, byte[] rangs) {
		this.debut = debut;
		this.sommets = sommets;
		this.rangs = rangs;
	}

	/** Remplit la mémoire à partir de « debut » (quadCount x 4 x SOMMET octets). */
	static void prendre(ShipLayerMesh maillage, long debut) {
		Capture c = new Capture(debut, maillage.quadCount() * 4, ((MaillageGarde) (Object) maillage).smoothships$rangs());
		emettre(maillage, SUR_PLACE, c, CIEL_PLEIN, SANS_OMBRAGE);
		if (c.ecrits != c.sommets) throw new IllegalStateException(c.ecrits + " vertices instead of " + c.sommets);
	}

	/** Sous un pack de shaders : Iris complète chaque sommet lui-même (normale, tangente...) quand le jeu écrit dans son tampon. */
	static MeshData parIris(ShipLayerMesh maillage, Matrix4f pose, ByteBufferBuilder memoire, int lumiere, float[] ombrages) {
		BufferBuilder b = new BufferBuilder(memoire, PrimitiveTopology.QUADS, DefaultVertexFormat.BLOCK);
		emettre(maillage, pose, b, lumiere, ombrages);
		return b.buildOrThrow();
	}

	static MeshData parIris(ShipLayerMesh maillage, ByteBufferBuilder memoire) { return parIris(maillage, SUR_PLACE, memoire, CIEL_PLEIN, SANS_OMBRAGE); }

	static void emettre(ShipLayerMesh maillage, Matrix4f pose, VertexConsumer ici, int lumiere, float[] ombrages) {
		vers = ici;
		try {
			maillage.emit(pose, ici, lumiere, ombrages);
		} finally {
			vers = null;
		}
	}

	@Override
	public void addVertex(float x, float y, float z, int couleur, float u, float v, int voile, int lumiere, float nx, float ny, float nz) {
		if (ecrits >= sommets) throw new IllegalStateException("more vertices than announced");
		int rang = rangs[ecrits >> 2];
		if (rang < 0) throw new IllegalStateException("shade index " + rang);
		long o = debut + (long) ecrits++ * SOMMET;
		MemoryUtil.memPutFloat(o, x);
		MemoryUtil.memPutFloat(o + 4, y);
		MemoryUtil.memPutFloat(o + 8, z);
		MemoryUtil.memPutInt(o + 12, ARGB.toABGR(couleur));
		MemoryUtil.memPutFloat(o + 16, u);
		MemoryUtil.memPutFloat(o + 20, v);
		MemoryUtil.memPutShort(o + 24, (short) lumiere);
		MemoryUtil.memPutShort(o + 26, (short) (lumiere >>> 16 & 255 | rang << 8)); // la lumière du ciel tient sur 8 bits
	}

	// SpaceCraft écrit des sommets entiers ; toute autre façon d'écrire veut dire qu'il a changé.
	@Override public VertexConsumer addVertex(float x, float y, float z) { throw inconnu(); }
	@Override public VertexConsumer setColor(int r, int g, int b, int a) { throw inconnu(); }
	@Override public VertexConsumer setColor(int couleur) { throw inconnu(); }
	@Override public VertexConsumer setUv(float u, float v) { throw inconnu(); }
	@Override public VertexConsumer setUv1(int u, int v) { throw inconnu(); }
	@Override public VertexConsumer setUv2(int u, int v) { throw inconnu(); }
	@Override public VertexConsumer setNormal(float x, float y, float z) { throw inconnu(); }
	@Override public VertexConsumer setLineWidth(float l) { throw inconnu(); }

	static IllegalStateException inconnu() { return new IllegalStateException("unknown vertex writing"); }
}
