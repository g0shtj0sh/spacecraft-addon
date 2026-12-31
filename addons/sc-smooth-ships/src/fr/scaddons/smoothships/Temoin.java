package fr.scaddons.smoothships;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Un pilote peut dessiner faux sans lever d'erreur. Avant de lui confier un vaisseau, la même petite image est dessinée deux fois
 * hors écran : à la façon du jeu (sommets calculés par le processeur), puis à la nôtre (trois tampons à la suite, deux poses, tous
 * les rangs d'ombrage, une face cachée). La carte la rend quand elle est prête, le jeu n'attend pas ; pendant ces quelques images,
 * SpaceCraft dessine lui-même.
 */
final class Temoin {
	private static final int CASES = 16, TOTAL = CASES * CASES, PIXELS = 8, COTE = CASES * PIXELS, POIDS = COTE * COTE * 4;
	/** Première case de chaque tampon, puis la fin. */
	private static final int[] TAMPONS = {0, 96, 176, TOTAL};
	/** Écart permis par couleur, sur 255 ; en dessous de ce nombre de couleurs, l'image du jeu elle-même n'a pas été rendue. */
	private static final int ECART = 3, COULEURS = 60, ESSAIS = 5;
	private static final long PAUSE = 1_000_000_000L;
	private static final List<String> CONNUS = List.of("Position", "Color", "UV0", "UV2", "Normal", "mc_Entity", "mc_midTexCoord", "at_tangent", "at_midBlock");

	/** Un contrôle : le jeu seul, ou la lecture de nos tampons sous un pack de shaders. */
	static final class Voie {
		final String nom;
		private boolean demande, parti, fini;
		private int essais;
		private long depuis;
		String verdict = "not needed yet";

		private Voie(String nom) { this.nom = nom; }

		/** Vrai quand la carte graphique a rendu la bonne image. Sinon le contrôle est demandé, pour la fin de cette image. */
		boolean bon() {
			if (!fini) demande = true;
			return fini;
		}

		void refaire() {
			if (parti) return;
			demande = fini = false;
			essais = 0;
		}

		private boolean aFaire(long t) { return demande && !parti && !fini && (essais == 0 || t - depuis >= PAUSE); }
	}

	static final Voie JEU = new Voie("game"), PACK = new Voie("shader packs");

	private Temoin() {}

	/** Fin d'image, hors de toute passe. « panne » reçoit la raison si la carte dessine faux. */
	static void finImage(Disposition disposition, Consumer<RuntimeException> panneJeu, Consumer<RuntimeException> pannePack) {
		long t = System.nanoTime();
		if (JEU.aFaire(t)) lancer(JEU, t, panneJeu, new Jeu());
		if (PACK.aFaire(t) && disposition != null) {
			if (disposition.attributs().equals(CONNUS)) lancer(PACK, t, pannePack, new Pack(disposition));
			else sansControle(PACK, "unknown vertex attributes " + disposition.attributs());
		}
	}

	private static void sansControle(Voie v, String raison) {
		v.fini = true;
		v.verdict = "not checked (" + raison + ")";
		SmoothShips.LOG.warn("Graphics card not checked for {}: {}", v.nom, raison);
	}

	private static void lancer(Voie v, long t, Consumer<RuntimeException> panne, Scene s) {
		v.parti = true;
		v.essais++;
		v.depuis = t;
		GpuDevice carte = RenderSystem.getDevice();
		List<AutoCloseable> aRendre = new ArrayList<>();
		boolean confie = false;
		try {
			int usage = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC;
			GpuTexture couleur = garder(aRendre, carte.createTexture(() -> "Ship witness", usage, GpuFormat.RGBA8_UNORM, COTE, COTE, 1, 1));
			GpuTexture profondeur = garder(aRendre, carte.createTexture(() -> "Ship witness depth", usage, GpuFormat.D32_FLOAT, COTE, COTE, 1, 1));
			GpuTextureView vue = garder(aRendre, carte.createTextureView(couleur)), fond = garder(aRendre, carte.createTextureView(profondeur));
			GpuBuffer lu = garder(aRendre, carte.createBuffer(() -> "Ship witness result", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, POIDS * 2L));
			s.preparer(carte, aRendre);
			for (int i = 0; i < 2; i++) {
				boolean notre = i == 1;
				CommandEncoder c = carte.createCommandEncoder();
				try (RenderPass r = c.createRenderPass(() -> "Ship witness", vue, Optional.of(new Vector4f(0, 0, 0, 0)), fond, OptionalDouble.of(0))) {
					s.dessiner(r, notre);
				}
				c.copyTextureToBuffer(couleur, lu, i * (long) POIDS, notre ? () -> lire(v, lu, aRendre, panne) : () -> {}, 0);
			}
			confie = true;
		} catch (RuntimeException | LinkageError e) {
			v.parti = v.demande = false;
			v.verdict = "failed";
			panne.accept(e instanceof RuntimeException r ? r : new IllegalStateException(e));
		} finally {
			if (!confie) rendre(aRendre);
		}
	}

	private static void lire(Voie v, GpuBuffer lu, List<AutoCloseable> aRendre, Consumer<RuntimeException> panne) {
		v.parti = false;
		try (GpuBufferSlice.MappedView m = lu.map(true, false)) {
			juger(v, m.data(), panne);
		} catch (RuntimeException | LinkageError e) {
			illisible(v, e.toString());
		} finally {
			rendre(aRendre);
		}
	}

	private static void juger(Voie v, ByteBuffer d, Consumer<RuntimeException> panne) {
		Set<Integer> couleurs = new HashSet<>();
		int fausses = 0, premiere = -1, pire = 0;
		for (int c = 0; c < TOTAL; c++) {
			int o = ((c / CASES * PIXELS + PIXELS / 2) * COTE + c % CASES * PIXELS + PIXELS / 2) * 4, ecart = 0;
			couleurs.add(d.getInt(o));
			for (int k = 0; k < 4; k++) ecart = Math.max(ecart, Math.abs((d.get(o + k) & 255) - (d.get(POIDS + o + k) & 255)));
			pire = Math.max(pire, ecart);
			if (ecart > ECART && fausses++ == 0) premiere = c;
		}
		if (couleurs.size() < COULEURS) {
			illisible(v, couleurs.size() + " colours read back");
			return;
		}
		if (fausses > 0) {
			v.demande = false;
			v.verdict = "wrong image, " + fausses + " of " + TOTAL + " squares";
			panne.accept(new IllegalStateException("this graphics card draws " + fausses + " squares of " + TOTAL + " wrong (first " + premiere + ", worst difference " + pire + ")"));
			return;
		}
		v.fini = true;
		v.verdict = "same image as the game";
		SmoothShips.LOG.info("Graphics card checked for {}: {} (worst difference {})", v.nom, v.verdict, pire);
	}

	/** L'image du jeu elle-même ne revient pas : cela ne dit rien de la nôtre. */
	private static void illisible(Voie v, String raison) {
		if (v.essais >= ESSAIS) sansControle(v, raison);
		else v.verdict = "unreadable, trying again (" + raison + ")";
	}

	private static <T extends AutoCloseable> T garder(List<AutoCloseable> l, T t) {
		l.add(t);
		return t;
	}

	private static void rendre(List<AutoCloseable> l) {
		for (AutoCloseable a : l.reversed()) try {
			a.close();
		} catch (Exception e) {
			SmoothShips.LOG.warn("Witness not released: {}", e.toString());
		}
		l.clear();
	}

	private interface Scene {
		void preparer(GpuDevice carte, List<AutoCloseable> aRendre);

		void dessiner(RenderPass r, boolean notre);
	}

	/** Le coin « s » (0 à 3) de la case « c », dans un carré de côté 1, sens direct. */
	private static Vector3f coin(int c, int s, float z) {
		return new Vector3f((c % CASES + (s == 1 || s == 2 ? 1 : 0)) / (float) CASES, (c / CASES + (s >= 2 ? 1 : 0)) / (float) CASES, z);
	}

	private static GpuBuffer tampon(GpuDevice carte, List<AutoCloseable> l, long de, long poids) {
		return garder(l, carte.createBuffer(() -> "Ship witness vertices", GpuBuffer.USAGE_VERTEX, MemoryUtil.memByteBuffer(de, (int) poids)));
	}

	private static void indexer(RenderPass r) {
		RenderSystem.AutoStorageIndexBuffer suite = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		GpuBuffer index = suite.getBuffer((TOTAL + CASES) * 6);
		r.setIndexBuffer(index, suite.type());
	}

	/** Sans shader : le programme du jeu sur des sommets finis, contre nos sommets bruts, notre programme et nos états. */
	private static final class Jeu implements Scene {
		private static final int CIEL = 11, BLOC = 5 << 4;
		private final GpuBuffer[] duJeu = new GpuBuffer[3], aNous = new GpuBuffer[3];
		private final int[] faces = new int[3];
		private GpuBufferSlice[] etats;
		private GpuBufferSlice projection, brume, matrices;
		private GpuTextureView texture, lumiere;

		@Override
		public void preparer(GpuDevice carte, List<AutoCloseable> l) {
			Random h = new Random(26);
			float[] ombrages = new float[Dessin.RANGS];
			for (int i = 0; i < ombrages.length; i++) ombrages[i] = 0.3F + 0.7F * i / ombrages.length;
			Matrix4f[] poses = {new Matrix4f().translation(3, -2, 1).rotateXYZ(0.3F, 1.1F, -0.7F), new Matrix4f().translation(-1, 0.5F, -4).rotateXYZ(-0.8F, 0.2F, 2.4F)};
			for (int b = 0; b < 3; b++) {
				Matrix4f pose = poses[b & 1], retour = new Matrix4f(pose).invert();
				// Le dernier tampon finit par une rangée plus loin, derrière le premier : la profondeur doit la cacher.
				int n = TAMPONS[b + 1] - TAMPONS[b], cachees = b == 2 ? CASES : 0;
				faces[b] = n + cachees;
				long poids = faces[b] * 4L * Capture.SOMMET, m = MemoryUtil.nmemAllocChecked(poids * 2), o = m;
				try {
					for (int i = 0; i < faces[b]; i++) {
						int c = i < n ? TAMPONS[b] + i : i - n, rang = (c * 37 + b) % Dessin.RANGS, teinte = h.nextInt() | 0xFF40_4040, bloc = h.nextInt(16) << 4, ciel = h.nextInt(16) << 4;
						float u = (h.nextInt(16) + 0.5F) / 16, v = (h.nextInt(16) + 0.5F) / 16;
						if (SmoothShips.essai("witness") && c == 40) rang ^= 64;
						for (int s = 0; s < 4; s++, o += Capture.SOMMET) {
							Vector3f p = coin(c, s, i < n ? -0.5F : -1.5F), q = retour.transformPosition(new Vector3f(p));
							sommet(o, q, teinte, u, v, bloc, ciel | rang << 8);
							int finie = teinte & 0xFF00_0000;
							for (int k = 0; k < 24; k += 8) finie |= (int) ((teinte >>> k & 255) * ombrages[(c * 37 + b) % Dessin.RANGS]) << k;
							sommet(o + poids, p, finie, u, v, Math.max(bloc, BLOC), ciel * CIEL / 15);
						}
					}
					aNous[b] = tampon(carte, l, m, poids);
					duJeu[b] = tampon(carte, l, m + poids, poids);
				} finally {
					MemoryUtil.nmemFree(m);
				}
			}
			etats = Dessin.etats(poses, CIEL << 20 | BLOC, ombrages);
			Projection plate = new Projection();
			plate.setupOrtho(0.1F, 2, 1, 1, false);
			projection = garder(l, new ProjectionMatrixBuffer("ship witness")).getBuffer(plate);
			ByteBuffer loin = MemoryUtil.memCalloc(FogRenderer.FOG_UBO_SIZE);
			try {
				Std140Builder.intoBuffer(loin).putVec4(0, 0, 0, 0).putFloat(1e6F).putFloat(2e6F).putFloat(1e6F).putFloat(2e6F).putFloat(1e6F).putFloat(1e6F);
				brume = garder(l, carte.createBuffer(() -> "Ship witness fog", GpuBuffer.USAGE_UNIFORM, loin.clear())).slice();
			} finally {
				MemoryUtil.memFree(loin);
			}
			matrices = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f());
			texture = image(carte, l, h);
			lumiere = image(carte, l, h);
		}

		private static void sommet(long o, Vector3f p, int couleur, float u, float v, int bloc, int ciel) {
			MemoryUtil.memPutFloat(o, p.x);
			MemoryUtil.memPutFloat(o + 4, p.y);
			MemoryUtil.memPutFloat(o + 8, p.z);
			MemoryUtil.memPutInt(o + 12, couleur);
			MemoryUtil.memPutFloat(o + 16, u);
			MemoryUtil.memPutFloat(o + 20, v);
			MemoryUtil.memPutShort(o + 24, (short) bloc);
			MemoryUtil.memPutShort(o + 26, (short) ciel);
		}

		private static GpuTextureView image(GpuDevice carte, List<AutoCloseable> l, Random h) {
			GpuTexture t = garder(l, carte.createTexture(() -> "Ship witness texture", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, GpuFormat.RGBA8_UNORM, 16, 16, 1, 1));
			try (NativeImage n = new NativeImage(16, 16, false)) {
				for (int i = 0; i < 256; i++) n.setPixelABGR(i & 15, i >> 4, h.nextInt() | 0xFF80_8080);
				carte.createCommandEncoder().writeToTexture(t, n);
			}
			return garder(l, carte.createTextureView(t));
		}

		@Override
		public void dessiner(RenderPass r, boolean notre) {
			r.setPipeline(notre ? Dessin.PLEIN : RenderPipelines.SOLID_BLOCK);
			RenderSystem.bindDefaultUniforms(r);
			r.setUniform("Projection", projection);
			r.setUniform("Fog", brume);
			r.setUniform("DynamicTransforms", matrices);
			r.bindTexture("Sampler0", texture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			r.bindTexture("Sampler2", lumiere, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			indexer(r);
			for (int b = 0; b < 3; b++) {
				if (notre) r.setUniform("Ship", etats[b & 1]);
				r.setVertexBuffer(0, (notre ? aNous : duJeu)[b].slice());
				r.drawIndexed(faces[b] * 6, 1, 0, 0, 0);
			}
		}
	}

	/** Sous un pack : son programme est le même pour les deux dessins, seule la lecture des sommets change. C'est elle qu'on compare. */
	private static final class Pack implements Scene {
		private final Disposition d;
		private final RenderPipeline entier, separe;
		private final GpuBuffer[] duJeu = new GpuBuffer[3], fixes = new GpuBuffer[3], couleurs = new GpuBuffer[3], lumieres = new GpuBuffer[3];

		Pack(Disposition d) {
			this.d = d;
			entier = programme("whole", new VertexFormat[] {d.format()});
			separe = programme("split", d.liaisons());
		}

		private static RenderPipeline programme(String nom, VertexFormat[] liaisons) {
			Identifier source = Identifier.fromNamespaceAndPath(SmoothShips.ID, "core/witness");
			RenderPipeline.Builder b = RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath(SmoothShips.ID, "pipeline/witness_" + nom))
				.withVertexShader(source).withFragmentShader(source).withPrimitiveTopology(PrimitiveTopology.QUADS).withDepthStencilState(DepthStencilState.DEFAULT);
			for (int i = 0; i < liaisons.length; i++) b.withVertexBinding(i, liaisons[i]);
			return b.build();
		}

		@Override
		public void preparer(GpuDevice carte, List<AutoCloseable> l) {
			Random h = new Random(26);
			for (int b = 0; b < 3; b++) {
				int n = TAMPONS[b + 1] - TAMPONS[b], sommets = n * 4;
				long tout = (long) sommets * d.sommet(), fixe = (long) sommets * d.fixe(), petit = sommets * 4L, m = MemoryUtil.nmemAllocChecked(tout + fixe + petit * 2);
				try {
					long f = m + tout, c = f + fixe, e = c + petit;
					for (int i = 0; i < n; i++) {
						int[] face = h.ints(d.sommet() / 4).toArray();
						for (int s = 0; s < 4; s++) {
							long o = m + (i * 4L + s) * d.sommet();
							for (int k = 0; k < face.length; k++) MemoryUtil.memPutInt(o + k * 4L, face[k]);
							Vector3f p = coin(TAMPONS[b] + i, s, 0);
							MemoryUtil.memPutFloat(o, p.x);
							MemoryUtil.memPutFloat(o + 4, p.y);
							MemoryUtil.memPutFloat(o + 8, 0);
							for (VertexFormatElement a : d.format().getElements()) if (a.format() == GpuFormat.RG32_FLOAT) { // jamais un nombre infini
								MemoryUtil.memPutFloat(o + a.offset(), (face[a.offset() / 4] & 1023) / 1024F);
								MemoryUtil.memPutFloat(o + a.offset() + 4, (face[a.offset() / 4 + 1] & 1023) / 1024F);
							}
							int rang = i * 4 + s;
							d.copier(o, f + (long) rang * d.fixe());
							MemoryUtil.memPutInt(c + rang * 4L, MemoryUtil.memGetInt(o + d.couleur()));
							MemoryUtil.memPutInt(e + rang * 4L, MemoryUtil.memGetInt(o + d.lumiere()) ^ (SmoothShips.essai("witness-pack") && i == 40 ? 7 : 0));
						}
					}
					duJeu[b] = tampon(carte, l, m, tout);
					fixes[b] = tampon(carte, l, f, fixe);
					couleurs[b] = tampon(carte, l, c, petit);
					lumieres[b] = tampon(carte, l, e, petit);
				} finally {
					MemoryUtil.nmemFree(m);
				}
			}
		}

		@Override
		public void dessiner(RenderPass r, boolean notre) {
			Packs.sansPack(() -> {
				r.setPipeline(notre ? separe : entier);
				indexer(r);
				for (int b = 0; b < 3; b++) {
					if (notre) d.lier(r, fixes[b], couleurs[b], lumieres[b]);
					else r.setVertexBuffer(0, duJeu[b].slice());
					r.drawIndexed((TAMPONS[b + 1] - TAMPONS[b]) * 6, 1, 0, 0, 0);
				}
			});
		}
	}
}
