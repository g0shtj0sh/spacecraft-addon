package fr.scaddons.smoothships;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.util.ARGB;
import org.lwjgl.system.MemoryUtil;

/**
 * Couleur et lumière d'un maillage gardé sous un pack de shaders, chacune dans son tampon. Les faces sont rangées par direction :
 * quand le vaisseau tourne, une direction n'est récrite que si son ombrage a bougé d'une nuance, et tout redevient exact dès que
 * le vaisseau se stabilise. Un vaisseau droit, même en vol, ne récrit rien.
 */
final class Habit {
	private static final int USAGE = GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST;
	private static final float NUANCE = 1 / 255F;
	private static final long REPOS = 200_000_000L;
	private static final int[] TABLE = new int[256];
	/** Pour le journal : sommets récrits, et combien pendant une deuxième passe de la même image (attendu : 0). */
	static long recrits, doubles;

	final GpuBuffer couleurs, lumieres;
	/** Face d'origine de chaque face rangée. */
	private final int[] ordre;
	/** Directions présentes, puis première face de chacune et, à la fin, le nombre de faces. */
	private final byte[] directions;
	private final int[] places;
	private final float[] ecrits;
	private float[] demande;
	private int lumiere;
	private long bouge;
	private boolean exact = true;
	private int imageRecrite = -1;
	/** Inscrit dans un dessin pas encore exécuté : ses tampons ne doivent plus changer. */
	boolean engage;

	Habit(ShipLayerMesh maillage, int[] ordre, int lumiere, float[] ombrages) {
		byte[] rangs = ((MaillageGarde) (Object) maillage).smoothships$rangs();
		this.ordre = ordre;
		int[] debuts = new int[129];
		byte[] vues = new byte[128];
		int n = 0;
		for (int i = 0; i < ordre.length; i++) if (i == 0 || rangs[ordre[i]] != vues[n - 1]) {
			vues[n] = rangs[ordre[i]];
			debuts[n++] = i;
		}
		debuts[n] = ordre.length;
		directions = Arrays.copyOf(vues, n);
		places = Arrays.copyOf(debuts, n + 1);
		ecrits = new float[n];
		for (int i = 0; i < n; i++) ecrits[i] = ombrages[directions[i]];
		demande = ombrages;
		this.lumiere = lumiere;
		int poids = ordre.length * 16;
		long t = MemoryUtil.nmemAllocChecked(poids * 2L);
		try {
			cuire(maillage, ordre, lumiere, ombrages, t, t + poids);
			Memoire.peutEtreRefuser(2);
			couleurs = RenderSystem.getDevice().createBuffer(() -> "Ship colours", USAGE, MemoryUtil.memByteBuffer(t, poids));
			GpuBuffer l = null;
			try {
				Memoire.peutEtreRefuser(3);
				l = RenderSystem.getDevice().createBuffer(() -> "Ship light", USAGE, MemoryUtil.memByteBuffer(t + poids, poids));
			} finally {
				if (l == null) couleurs.close();
			}
			lumieres = l;
		} finally {
			MemoryUtil.nmemFree(t);
		}
	}

	/** Faces rangées par direction ; dans une même direction, l'ordre d'origine reste. */
	static int[] ranger(byte[] rangs) {
		int[] suivante = new int[129], ordre = new int[rangs.length];
		for (byte r : rangs) {
			if (r < 0) throw new IllegalStateException("shade index " + r);
			suivante[r + 1]++;
		}
		for (int i = 0; i < 128; i++) suivante[i + 1] += suivante[i];
		for (int q = 0; q < rangs.length; q++) ordre[suivante[rangs[q]]++] = q;
		return ordre;
	}

	/** Met les tampons à cet état du monde. Faux si un dessin en attente a encore besoin de l'état d'avant. */
	boolean mettre(ShipLayerMesh maillage, int monde, float[] o, long maintenant, int image) {
		if (o != demande && !Arrays.equals(o, demande)) {
			bouge = maintenant;
			exact = false;
		}
		boolean teintes = !exact && (maintenant - bouge > REPOS || ecart(o));
		if ((teintes || monde != lumiere) && engage) return false;
		demande = o;
		if (!teintes && monde == lumiere) return true;
		MaillageGarde m = (MaillageGarde) (Object) maillage;
		long avant = recrits, t = MemoryUtil.nmemAllocChecked(ordre.length * 16L);
		try {
			if (teintes) reteindre(m.smoothships$couleurs(), o, maintenant - bouge > REPOS, t);
			if (monde != lumiere) {
				eclairer(m.smoothships$lumieres(), ordre, lumiere = monde, t);
				envoyer(lumieres, t, 0, ordre.length);
			}
		} finally {
			MemoryUtil.nmemFree(t);
		}
		if (imageRecrite == image) doubles += recrits - avant;
		imageRecrite = image;
		return true;
	}

	private boolean ecart(float[] o) {
		for (int i = 0; i < ecrits.length; i++) if (Math.abs(o[directions[i]] - ecrits[i]) >= NUANCE) return true;
		return false;
	}

	private void reteindre(int[] cuites, float[] o, boolean stable, long t) {
		int de = -1;
		for (int i = 0; i < ecrits.length; i++) {
			float s = o[directions[i]];
			if (stable ? s != ecrits[i] : Math.abs(s - ecrits[i]) >= NUANCE) {
				teindre(cuites, ordre, places[i], places[i + 1], ecrits[i] = s, t);
				if (de < 0) de = places[i];
			} else if (de >= 0) {
				envoyer(couleurs, t, de, places[i]);
				de = -1;
			}
		}
		if (de >= 0) envoyer(couleurs, t, de, ordre.length);
		exact = stable;
	}

	/** Couleurs et lumières de toutes les faces rangées, pour cet état du monde. */
	static void cuire(ShipLayerMesh maillage, int[] ordre, int monde, float[] ombrages, long couleurs, long lumieres) {
		MaillageGarde m = (MaillageGarde) (Object) maillage;
		byte[] rangs = m.smoothships$rangs();
		for (int a, de = 0; de < ordre.length; de = a) {
			for (a = de + 1; a < ordre.length && rangs[ordre[a]] == rangs[ordre[de]]; a++) {}
			teindre(m.smoothships$couleurs(), ordre, de, a, ombrages[rangs[ordre[de]]], couleurs);
		}
		eclairer(m.smoothships$lumieres(), ordre, monde, lumieres);
	}

	/** Une direction entière : la multiplication du jeu (ARGB.scaleRGB) est faite une fois par valeur possible, pas par sommet. */
	private static void teindre(int[] cuites, int[] ordre, int de, int a, float ombrage, long t) {
		for (int v = 0; v < 256; v++) TABLE[v] = ARGB.scaleRGB(v, ombrage) & 255;
		for (int i = de; i < a; i++) {
			long o = t + i * 16L;
			for (int s = ordre[i] * 4, fin = s + 4; s < fin; s++, o += 4) {
				int c = cuites[s];
				MemoryUtil.memPutInt(o, TABLE[c >> 16 & 255] | TABLE[c >> 8 & 255] << 8 | TABLE[c & 255] << 16 | c & 0xFF00_0000);
			}
		}
	}

	/** Lumière des blocs : la plus forte des deux ; ciel : celui du vaisseau, réduit par celui du monde. */
	private static void eclairer(int[] cuites, int[] ordre, int monde, long t) {
		int bloc = monde & 65535, ciel = monde >>> 20 & 15;
		for (int q : ordre) for (int s = q * 4, fin = s + 4; s < fin; s++, t += 4)
			MemoryUtil.memPutInt(t, Math.max(cuites[s] & 65535, bloc) | (cuites[s] >>> 16) * ciel / 15 << 16);
	}

	/** La carte peut encore lire ce tampon pour l'image d'avant : le pilote copie ou attend, à son choix ; {@link Voie} garde la façon la plus rapide. */
	private static void envoyer(GpuBuffer vers, long t, int de, int a) {
		recrits += (a - de) * 4L;
		CommandEncoder e = RenderSystem.getDevice().createCommandEncoder();
		GpuBufferSlice place = vers.slice(de * 16L, (a - de) * 16L);
		ByteBuffer donnees = MemoryUtil.memByteBuffer(t + de * 16L, (a - de) * 16);
		if (Voie.parCopie()) e.copyToBuffer(e.transientMemory().uploadStaging(donnees, 4, GpuBuffer.USAGE_COPY_SRC), place);
		else {
			Voie.peutEtreAttendre();
			e.writeToBuffer(place, donnees);
		}
	}

	long octets() { return couleurs.size() + lumieres.size(); }

	void rendre() {
		couleurs.close();
		lumieres.close();
	}
}
