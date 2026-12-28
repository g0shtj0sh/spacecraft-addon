package fr.scaddons.smoothships;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.lwjgl.opengl.ATIMeminfo;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.NVXGPUMemoryInfo;
import org.lwjgl.system.MemoryUtil;

/**
 * Les maillages gardés dans la carte graphique. Un maillage visible n'est jamais refusé faute de place : sans nous, le jeu
 * enverrait les mêmes sommets à la carte à chaque image, il n'y aurait rien à gagner. Le plafond ne compte que pour ceux
 * qu'on ne voit plus.
 */
public final class Memoire {
	private static final long SECONDE = 1_000_000_000L, BALAI = SECONDE / 2;
	/** Hors de vue : gardé une minute s'il a servi, pour ne rien refaire quand on se retourne ; très peu s'il vient d'être remplacé (volet, piston). */
	private static final long OUBLI = 60 * SECONDE, OUBLI_COURT = 2 * SECONDE, SERVI = 3 * SECONDE;
	/** Un maillage n'est gardé qu'à sa 3e image : certains (effets) sont refaits à chaque image et ne resserviront pas. */
	private static final int IMAGES_AVANT = 3;
	/** Faces capturées par image : l'arrivée de plusieurs gros vaisseaux s'étale au lieu de figer une image. */
	static final int FACES_MIN = 60_000, FACES_MAX = 400_000;

	public static final class Tampon {
		private final WeakReference<ShipLayerMesh> maillage;
		private GpuBuffer carte;
		int quads;
		private long vu, premier;
		private int image, images;
		/** Sous un pack de shaders : couleur et lumière à part ; null sinon. */
		Habit habit;

		private Tampon(ShipLayerMesh maillage) { this.maillage = new WeakReference<>(maillage); }

		GpuBuffer carte() { return carte; }

		private long rendre() {
			long n = carte.size();
			carte.close();
			carte = null; // le compte d'images reste : au retour, il est repris tout de suite
			if (habit != null) {
				n += habit.octets();
				habit.rendre();
				habit = null;
			}
			return n;
		}
	}

	/** Les tampons seulement : un vaisseau détruit ou un morceau remplacé n'est pas retenu dans la mémoire du jeu. */
	private static final List<Tampon> gardes = new ArrayList<>();
	private static long octets, balai, plafond, attente;
	private static int image, faces = FACES_MIN, reste = FACES_MIN;
	private static boolean controle, controlePack;
	static int crees;

	private Memoire() {}

	/** Le tampon de ce maillage, créé au besoin et mis à cet état du monde ; null tant que SpaceCraft doit encore l'écrire lui-même. */
	static Tampon tampon(ShipLayerMesh maillage, long maintenant, Disposition pack, int lumiere, float[] ombrages) {
		MaillageGarde porte = (MaillageGarde) (Object) maillage;
		Tampon t = porte.smoothships$tampon();
		if (t == null) porte.smoothships$tampon(t = new Tampon(maillage));
		if (t.image != image || t.images == 0) {
			t.image = image;
			if (t.images < IMAGES_AVANT) t.images++;
		}
		t.vu = maintenant;
		if (t.carte != null) {
			if (pack == null) return t.habit == null ? t : null; // un shader vient d'être allumé ou coupé : tout est rendu en fin d'image
			return t.habit != null && t.habit.mettre(maillage, lumiere, ombrages, maintenant, image) ? t : null;
		}
		int quads = maillage.quadCount();
		long poids = quads * 4L * (pack == null ? Capture.SOMMET : pack.sommet());
		if (t.images < IMAGES_AVANT || poids > Integer.MAX_VALUE) return null;
		// un maillage plus gros que le budget passe seul, en premier de son image
		if (quads > reste && reste < faces) {
			attente += quads;
			return null;
		}
		reste -= quads;
		if (pack == null) t.carte = creer(maillage, (int) poids);
		else creer(t, maillage, pack, lumiere, ombrages);
		t.quads = quads;
		t.premier = maintenant;
		gardes.add(t);
		octets += poids;
		crees++;
		return t;
	}

	private static void compter() {
		if (plafond != 0) return;
		plafond = plafond(Carte.memoire());
		SmoothShips.LOG.info("Keeps up to {} MB of ships out of sight on the graphics card", plafond >> 20);
	}

	/** Sous un pack de shaders : les sommets tels qu'Iris les complète, rangés par direction, sans ce qui dépend du monde. */
	private static void creer(Tampon t, ShipLayerMesh maillage, Disposition pack, int lumiere, float[] ombrages) {
		compter();
		int[] ordre = Habit.ranger(((MaillageGarde) (Object) maillage).smoothships$rangs());
		int poids = ordre.length * 4 * pack.fixe();
		long m = MemoryUtil.nmemAllocChecked(poids);
		try (ByteBufferBuilder memoire = new ByteBufferBuilder(ordre.length * 4 * pack.sommet())) {
			try (MeshData d = Capture.parIris(maillage, memoire)) {
				if (!pack.pour(d.drawState().format()) || d.drawState().vertexCount() != ordre.length * 4) throw new IllegalStateException("unexpected vertices " + d.drawState());
				long de = MemoryUtil.memAddress(d.vertexBuffer());
				for (int i = 0; i < ordre.length; i++) for (int s = 0; s < 4; s++) pack.copier(de + (ordre[i] * 4L + s) * pack.sommet(), m + (i * 4L + s) * pack.fixe());
			}
			if (!controlePack) {
				Controle.verifier(maillage, pack, memoire, m, ordre);
				controlePack = true;
			}
			t.carte = RenderSystem.getDevice().createBuffer(() -> "Ship section", GpuBuffer.USAGE_VERTEX, MemoryUtil.memByteBuffer(m, poids));
			t.habit = new Habit(maillage, ordre, lumiere, ombrages);
		} finally {
			MemoryUtil.nmemFree(m);
		}
	}

	private static GpuBuffer creer(ShipLayerMesh maillage, int poids) {
		compter();
		long m = MemoryUtil.nmemAllocChecked(poids);
		try {
			Capture.prendre(maillage, m);
			if (!controle) {
				Controle.verifier(maillage, m);
				controle = true;
			}
			return RenderSystem.getDevice().createBuffer(() -> "Ship section", GpuBuffer.USAGE_VERTEX, MemoryUtil.memByteBuffer(m, poids));
		} finally {
			MemoryUtil.nmemFree(m);
		}
	}

	/** Un seizième de la mémoire de la carte, de 256 à 512 Mo ; 256 Mo si on ne la connaît pas (0). Ce qui est en vue n'est jamais rendu. */
	static long plafond(long carte) { return Math.clamp(carte / 16, 256L << 20, 512L << 20); }

	/** Budget de l'image suivante : un huitième de ce qui a dû attendre, sans baisser avant que l'attente soit vide. */
	static int budget(int actuel, long attente) { return attente == 0 ? FACES_MIN : (int) Math.clamp(attente / 8, actuel, FACES_MAX); }

	/** Vrai si ce tampon hors de vue doit être rendu. */
	static boolean perime(long cache, long servi, boolean tropPlein) {
		return cache >= (tropPlein ? BALAI : servi >= SERVI ? OUBLI : OUBLI_COURT);
	}

	/** Fin d'image seulement : plus aucun dessin en attente ne pointe sur un tampon. */
	static void finImage(boolean toutRendre) {
		faces = budget(faces, attente);
		reste = faces;
		attente = 0;
		long t = System.nanoTime();
		if (toutRendre || !gardes.isEmpty() && t - balai >= BALAI) {
			balai = t;
			if (octets > plafond) gardes.sort(Comparator.comparingLong(v -> v.vu));
			gardes.removeIf(v -> {
				boolean enVue = v.image == image;
				if (!toutRendre && !v.maillage.refersTo(null) && (enVue || !perime(t - v.vu, v.vu - v.premier, octets > plafond))) return false;
				octets -= v.rendre();
				return true;
			});
		}
		image++;
	}

	static int nombre() { return gardes.size(); }

	static long octets() { return octets; }

	/** Mémoire de la carte graphique en octets, 0 si on ne sait pas (Vulkan, carte intégrée). Ne fait que lire. */
	private static final class Carte {
		static long memoire() {
			try {
				GLCapabilities c = GL.getCapabilities();
				if (c.GL_NVX_gpu_memory_info) return GL11C.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX) * 1024L;
				if (c.GL_ATI_meminfo) {
					int[] libre = new int[4];
					GL11C.glGetIntegerv(ATIMeminfo.GL_VBO_FREE_MEMORY_ATI, libre);
					return libre[0] * 1024L;
				}
			} catch (IllegalStateException | LinkageError e) {
				// pas d'OpenGL ici
			}
			return 0;
		}
	}
}
