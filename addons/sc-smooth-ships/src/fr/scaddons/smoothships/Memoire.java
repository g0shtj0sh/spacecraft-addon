package fr.scaddons.smoothships;

import com.mojang.blaze3d.GpuOutOfMemoryException;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import java.lang.management.ManagementFactory;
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

		private long octets() { return carte.size() + (habit == null ? 0 : habit.octets()); }

		private long rendre() {
			long n = octets();
			carte.close();
			carte = null; // le compte d'images reste : au retour, il est repris tout de suite
			if (habit != null) {
				habit.rendre();
				habit = null;
			}
			return n;
		}
	}

	/** Les tampons seulement : un vaisseau détruit ou un morceau remplacé n'est pas retenu dans la mémoire du jeu. */
	private static final List<Tampon> gardes = new ArrayList<>();
	private static long octets, balai, attente;
	/** Pour ce qui n'est plus en vue seulement, 0 avant le premier vaisseau ; relu de temps en temps, la place change sur certaines cartes. */
	private static long plafond, plafondLu;
	private static final long RELIRE = 5 * SECONDE, PAUSE = 5 * SECONDE;
	/** Allocations refusées : plus rien de neuf avant « reprise », et le plafond est divisé d'autant. */
	private static int refus;
	private static long reprise;
	private static boolean vider;
	/** Temps qu'il faut à SpaceCraft pour écrire une face sur cet ordinateur, en nanosecondes ; 0 si pas encore mesuré. */
	static double parFace;
	private static int image, faces = FACES_MIN, reste = FACES_MIN;
	private static boolean controle, controlePack;
	/** Poids de ce qui n'est pas en vue, au dernier balayage. */
	private static long cache;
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
		if (t.images < IMAGES_AVANT || poids > Integer.MAX_VALUE || refus > 0 && maintenant < reprise) return null;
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
		relire(0, System.nanoTime());
		SmoothShips.LOG.info("Keeps up to {} MB of ships out of sight on the graphics card", plafond >> 20);
	}

	private static void relire(long cache, long t) {
		plafondLu = t;
		plafond = SmoothShips.essai("small-memory") ? 128 * MO : Math.max(32 * MO, Carte.plafond(cache) >> refus);
	}

	/** La carte refuse de la place : ce vaisseau reste à SpaceCraft un moment et tout ce qui est hors de vue est rendu. Faux au 3e refus. */
	static boolean refuser() {
		if (++refus >= 3) return false;
		reprise = System.nanoTime() + PAUSE;
		vider = true;
		relire(0, System.nanoTime());
		SmoothShips.LOG.warn("The graphics card is out of memory: ships out of sight released, up to {} MB kept from now on", plafond >> 20);
		return true;
	}

	static void reessayer() {
		refus = 0;
		plafond = 0;
	}

	/** Pour les essais : la carte refuse le tampon numéro « rang » d'un maillage. */
	static void peutEtreRefuser(int rang) {
		if (SmoothShips.essai("refuse-" + rang) && refus < 2) throw new GpuOutOfMemoryException("test");
	}

	private static void chronometrer(long debut, int faces) {
		if (faces < 500) return;
		double n = (System.nanoTime() - debut) / (double) faces;
		parFace = parFace == 0 ? n : Math.min(parFace, n);
	}

	/** Sous un pack de shaders : les sommets tels qu'Iris les complète, rangés par direction, sans ce qui dépend du monde. */
	private static void creer(Tampon t, ShipLayerMesh maillage, Disposition pack, int lumiere, float[] ombrages) {
		compter();
		int[] ordre = Habit.ranger(((MaillageGarde) (Object) maillage).smoothships$rangs());
		int poids = ordre.length * 4 * pack.fixe();
		long m = MemoryUtil.nmemAllocChecked(poids);
		try (ByteBufferBuilder memoire = new ByteBufferBuilder(ordre.length * 4 * pack.sommet())) {
			long debut = System.nanoTime();
			try (MeshData d = Capture.parIris(maillage, memoire)) {
				chronometrer(debut, ordre.length);
				if (!pack.pour(d.drawState().format()) || d.drawState().vertexCount() != ordre.length * 4) throw new IllegalStateException("unexpected vertices " + d.drawState());
				long de = MemoryUtil.memAddress(d.vertexBuffer());
				for (int i = 0; i < ordre.length; i++) for (int s = 0; s < 4; s++) pack.copier(de + (ordre[i] * 4L + s) * pack.sommet(), m + (i * 4L + s) * pack.fixe());
			}
			if (!controlePack) {
				Controle.verifier(maillage, pack, memoire, m, ordre);
				controlePack = true;
			}
			peutEtreRefuser(1);
			GpuBuffer fixes = RenderSystem.getDevice().createBuffer(() -> "Ship section", GpuBuffer.USAGE_VERTEX, MemoryUtil.memByteBuffer(m, poids));
			try {
				t.habit = new Habit(maillage, ordre, lumiere, ombrages);
				t.carte = fixes;
			} finally {
				if (t.carte == null) fixes.close(); // les trois tampons, ou aucun
			}
		} finally {
			MemoryUtil.nmemFree(m);
		}
	}

	private static GpuBuffer creer(ShipLayerMesh maillage, int poids) {
		compter();
		long m = MemoryUtil.nmemAllocChecked(poids);
		try {
			long debut = System.nanoTime();
			Capture.prendre(maillage, m);
			chronometrer(debut, maillage.quadCount());
			if (!controle) {
				Controle.verifier(maillage, m);
				controle = true;
			}
			peutEtreRefuser(1);
			return RenderSystem.getDevice().createBuffer(() -> "Ship section", GpuBuffer.USAGE_VERTEX, MemoryUtil.memByteBuffer(m, poids));
		} finally {
			MemoryUtil.nmemFree(m);
		}
	}

	private static final long MO = 1L << 20;

	/** Place laissée à ce qu'on ne voit plus. NVIDIA dit la mémoire de la carte et ce qu'il en reste : presque pleine, on se fait petit. */
	static long plafondNvidia(long total, long libre) { return libre < 256 * MO ? 64 * MO : Math.clamp(total / 16, 128 * MO, 512 * MO); }

	/** AMD ne dit que ce qui reste : ce que nous gardons déjà hors de vue compte comme libre, sinon le plafond baisserait en gardant. */
	static long plafondAmd(long libre, long cache) { return Math.clamp((libre + cache) / 4, 64 * MO, 512 * MO); }

	/** Intel, Mac, Vulkan : souvent la mémoire de l'ordinateur elle-même ; 0 si on ne la connaît pas. */
	static long plafondPartage(long ordinateur) { return ordinateur == 0 ? 256 * MO : Math.clamp(ordinateur / 64, 128 * MO, 256 * MO); }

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
		if (toutRendre || vider || !gardes.isEmpty() && t - balai >= BALAI) {
			balai = t;
			cache = 0;
			for (Tampon v : gardes) if (v.image != image) cache += v.octets();
			if (cache > 64 * MO && t - plafondLu >= RELIRE) relire(cache, t);
			if (cache > plafond) gardes.sort(Comparator.comparingLong(v -> v.vu));
			gardes.removeIf(v -> {
				boolean enVue = v.image == image;
				if (!toutRendre && !v.maillage.refersTo(null) && (enVue || !vider && !perime(t - v.vu, v.vu - v.premier, cache > plafond))) return false;
				long n = v.rendre();
				octets -= n;
				if (!enVue) cache -= n;
				return true;
			});
			vider = false;
		}
		if (toutRendre) refus = 0;
		image++;
	}

	static int nombre() { return gardes.size(); }

	static long octets() { return octets; }

	static long plafond() { return plafond; }

	/** Ne fait que lire. */
	private static final class Carte {
		static long plafond(long cache) {
			try {
				GLCapabilities c = GL.getCapabilities();
				if (c.GL_NVX_gpu_memory_info) return plafondNvidia(GL11C.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX) * 1024L,
					GL11C.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX) * 1024L);
				if (c.GL_ATI_meminfo) {
					int[] libre = new int[4];
					GL11C.glGetIntegerv(ATIMeminfo.GL_VBO_FREE_MEMORY_ATI, libre);
					return plafondAmd(libre[0] * 1024L, cache);
				}
			} catch (IllegalStateException | LinkageError e) {
				// pas d'OpenGL ici
			}
			return plafondPartage(ordinateur());
		}

		private static long ordinateur() {
			try {
				return ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean o ? o.getTotalMemorySize() : 0;
			} catch (LinkageError e) {
				return 0;
			}
		}
	}
}
