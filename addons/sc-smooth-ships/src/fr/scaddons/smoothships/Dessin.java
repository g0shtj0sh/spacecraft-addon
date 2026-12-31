package fr.scaddons.smoothships;

import com.mojang.blaze3d.GpuOutOfMemoryException;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

/**
 * Pendant la préparation de l'image, SpaceCraft demande d'écrire ses maillages un par un dans le tampon du jeu : on les note à la
 * place, avec leur pose, leur lumière et leurs ombrages. Quand le jeu exécute ce dessin-là, on dessine nos tampons au même
 * endroit, avec notre programme ou, sous un pack de shaders essayé, avec celui du pack (vue et ombres). Le verre, le contour de la
 * caméra et tout ce qu'on ne reconnaît pas restent au rendu d'origine.
 */
public final class Dessin {
	static final int RANGS = 128;
	private static final int TAILLE = 64 + 16 + RANGS * 4;
	private static final boolean JOURNAL = Boolean.getBoolean("sc_smooth_ships.journal");
	static final RenderPipeline PLEIN = programme("solid", false);
	private static final RenderPipeline DECOUPE = programme("cutout", true);

	/** Ce qui change d'une image à l'autre pour un vaisseau. Les ombrages sont comparés par référence : une copie par vaisseau. */
	private record Etat(Matrix4f pose, int lumiere, float[] ombrages) implements DynamicUniformStorage.DynamicUniform {
		@Override
		public void write(ByteBuffer b) {
			Std140Builder s = Std140Builder.intoBuffer(b).putMat4f(pose).putIVec4(lumiere & 65535, lumiere >>> 20 & 15, 0, 0);
			for (int i = 0; i < RANGS; i += 4) s.putVec4(ombrage(i), ombrage(i + 1), ombrage(i + 2), ombrage(i + 3));
		}

		private float ombrage(int i) { return i < ombrages.length ? ombrages[i] : 1; }
	}

	private record Piece(Memoire.Tampon tampon, int etat, Matrix4f pose) {}

	/** Tout ce que nous dessinons à la place d'un dessin du jeu. */
	private static final class Lot {
		final PreparedRenderType type;
		final RenderPipeline programme;
		/** Sous un pack de shaders ; null sinon. */
		final Disposition pack;
		final List<Piece> pieces = new ArrayList<>();
		final Map<Etat, Integer> rangs = new HashMap<>();
		final List<Etat> etats = new ArrayList<>();
		int plusGrand;

		Lot(PreparedRenderType type, RenderPipeline programme, Disposition pack) {
			this.type = type;
			this.pack = pack;
			this.programme = programme;
		}
	}

	private static final Map<StagedVertexBuffer.Draw, Lot> lots = new IdentityHashMap<>();
	private static DynamicUniformStorage<Etat> etats;
	private static VertexConsumer attendu;
	private static StagedVertexBuffer.Draw dessin;
	private static PreparedRenderType type;
	private static RenderPipeline programme;
	private static Matrix4f pose = new Matrix4f();
	private static float[] ombrages = new float[0];
	private static ClientLevel monde;
	private static boolean panne, pannePack, essaye;
	/** Pourquoi nous nous sommes retirés, par façon de dessiner : "game", le nom d'un pack de shaders, ou PACKS pour tous. */
	private static final Map<String, String> raisons = new HashMap<>();
	private static final String JEU = "game", PACKS = "every shader pack";
	private static Disposition disposition;
	/** Ce qui dessinait à l'image d'avant : "" (rien), "game" ou le nom du pack de shaders. */
	private static String etait = JEU;
	private static int images, faces;
	private static long temps, tempsImage, depuis;
	/** Faces dessinées par nous, et toutes celles que SpaceCraft a présentées, sur cette image. */
	private static int facesImage, facesVues;

	private Dessin() {}

	private static RenderPipeline programme(String nom, boolean decoupe) {
		RenderPipeline.Builder b = RenderPipeline.builder()
			.withLocation(Identifier.fromNamespaceAndPath(SmoothShips.ID, "pipeline/ship_" + nom))
			.withBindGroupLayout(BindGroupLayouts.GLOBALS).withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.FOG).withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Ship", UniformType.UNIFORM_BUFFER).build())
			.withVertexShader(Identifier.fromNamespaceAndPath(SmoothShips.ID, "core/ship")).withFragmentShader("core/block")
			.withVertexBinding(0, DefaultVertexFormat.BLOCK).withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withDepthStencilState(DepthStencilState.DEFAULT);
		return (decoupe ? b.withShaderDefine("ALPHA_CUTOUT", 0.5F) : b).build();
	}

	/** Le jeu donne le tampon où écrire ce type de rendu : seules les deux couches opaques des vaisseaux nous intéressent. */
	public static void noter(RenderType demande, VertexConsumer tampon, StagedVertexBuffer.Draw d, List<StagedVertexBuffer.Draw> dessins, List<PreparedRenderType> types) {
		RenderPipeline p = demande == RenderTypes.solidMovingBlock() ? PLEIN : demande == RenderTypes.cutoutMovingBlock() ? DECOUPE : null;
		attendu = p == null ? null : tampon;
		if (p == null || d == dessin) return;
		dessin = d;
		programme = p;
		type = types.get(dessins.lastIndexOf(d));
	}

	/** Vrai si ce maillage sera dessiné par nous ; faux, SpaceCraft l'écrit comme d'habitude. */
	public static boolean prendre(ShipLayerMesh maillage, Matrix4f p, VertexConsumer tampon, int lumiere, float[] o) {
		if (Capture.vers != null || !Reglages.actif || attendu == null || tampon != attendu) return false;
		facesVues += maillage.quadCount();
		if (Balance.coupe()) return false;
		boolean pack = Packs.actif();
		if (pack ? pannePack : panne) return false;
		if (maillage.quadCount() == 0) return true;
		long debut = System.nanoTime();
		try {
			Disposition d = pack ? disposition() : null;
			if (pack && d == null) return false;
			if (!pack && !essaye) essayer();
			if (!(pack ? Temoin.PACK : Temoin.JEU).bon()) return false;
			// Copies : SpaceCraft réutilise ses objets d'une image à l'autre. Une par vaisseau, partagée par toutes ses sections.
			if (!pose.equals(p)) pose = new Matrix4f(p);
			if (!Arrays.equals(ombrages, o)) ombrages = o.clone();
			Memoire.Tampon t = Memoire.tampon(maillage, debut, d, lumiere, ombrages);
			if (t == null) return false;
			Lot l = lots.computeIfAbsent(dessin, x -> new Lot(type, d == null ? programme : d.programme(programme == DECOUPE), d));
			l.plusGrand = Math.max(l.plusGrand, t.quads);
			if (d != null) {
				t.habit.engage = true;
				l.pieces.add(new Piece(t, 0, pose));
				return true;
			}
			Etat e = new Etat(pose, lumiere, ombrages);
			Integer rang = l.rangs.get(e);
			if (rang == null) {
				l.rangs.put(e, rang = l.etats.size());
				l.etats.add(e);
			}
			l.pieces.add(new Piece(t, rang, pose));
			return true;
		} catch (GpuOutOfMemoryException | OutOfMemoryError e) {
			if (!Memoire.refuser()) tomber(e, pack);
			return false;
		} catch (RuntimeException | LinkageError e) {
			tomber(e, pack);
			return false;
		} finally {
			tempsImage += System.nanoTime() - debut;
		}
	}

	/** Une fois : le programme doit se compiler sur cette carte graphique avant qu'on lui confie quoi que ce soit. */
	private static void essayer() {
		if (ShipLayerMesh.SHADE_COUNT > RANGS) throw new IllegalStateException(ShipLayerMesh.SHADE_COUNT + " shade indices");
		for (RenderPipeline p : new RenderPipeline[] {PLEIN, DECOUPE})
			if (!RenderSystem.getDevice().precompilePipeline(p).isValid()) throw new IllegalStateException("shader refused by this graphics card");
		essaye = true;
	}

	/** Le rangement des sommets sous ce pack, ou null si ce dessin-là doit rester à SpaceCraft. */
	private static Disposition disposition() {
		if (!Packs.accepte()) return null;
		if (SmoothShips.essai("pack")) throw new IllegalStateException("test failure");
		VertexFormat f = type.pipeline().getVertexFormatBinding(0);
		if (f == null || f.equals(DefaultVertexFormat.BLOCK)) return null; // hors du monde (menus), Iris n'est pas dans le dessin
		if (disposition == null || !disposition.pour(f)) disposition = new Disposition(f);
		return disposition.pret(programme == DECOUPE) ? disposition : null;
	}

	/** Une panne sous un pack de shaders ne coupe que ce pack ; les autres et le jeu sans shader continuent. */
	private static void tomber(Throwable e, boolean pack) { tomber(e, pack ? Packs.nom() : JEU); }

	private static void tomber(Throwable e, String ou) {
		if (ou.equals(JEU)) panne = true;
		else pannePack = true;
		if (raisons.putIfAbsent(ou, String.valueOf(e.getMessage() == null ? e : e.getMessage())) != null) return;
		SmoothShips.LOG.error("Ships go back to SpaceCraft's own rendering ({}). Turning Smooth ships off and on tries again", ou, e);
		Rapport.prevenir(ou.equals(JEU) ? "game" : ou.equals(PACKS) ? "packs" : "pack", ou);
	}

	/** Le mod vient d'être éteint : au rallumage, tout est essayé de nouveau. */
	private static void oublier() {
		if (raisons.isEmpty()) return;
		raisons.clear();
		panne = pannePack = essaye = false;
		Temoin.JEU.refaire();
		Temoin.PACK.refaire();
		Memoire.reessayer();
		Balance.reessayer();
		Voie.refaire();
	}

	static Map<String, String> raisons() { return raisons; }

	static String etait() { return etait; }

	/** Ces poses sous cette lumière, écrites comme pour un vaisseau. */
	static GpuBufferSlice[] etats(Matrix4f[] poses, int lumiere, float[] ombrages) {
		if (etats == null) etats = new DynamicUniformStorage<>("Smooth ships", TAILLE, 64);
		return etats.writeUniforms(Arrays.stream(poses).map(p -> new Etat(p, lumiere, ombrages)).toArray(Etat[]::new));
	}

	public static void executer(StagedVertexBuffer.Draw d) {
		Lot l = lots.get(d);
		if (l == null) return;
		long debut = System.nanoTime();
		try {
			if (l.pack == null) dessiner(l);
			else dessinerPack(l);
		} catch (RuntimeException | LinkageError e) {
			tomber(e, l.pack != null);
		}
		tempsImage += System.nanoTime() - debut;
	}

	private static void dessiner(Lot l) {
		if (etats == null) etats = new DynamicUniformStorage<>("Smooth ships", TAILLE, 64);
		GpuBufferSlice[] tranches = etats.writeUniforms(l.etats.toArray(Etat[]::new));
		RenderSystem.AutoStorageIndexBuffer suite = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		GpuBuffer index = suite.getBuffer(l.plusGrand * 6);
		try (RenderPass r = passe(l, l.type.dynamicTransforms())) {
			r.setIndexBuffer(index, suite.type());
			int etat = -1;
			for (Piece p : l.pieces) {
				if (p.etat != etat) r.setUniform("Ship", tranches[etat = p.etat]);
				r.setVertexBuffer(0, p.tampon.carte().slice());
				r.drawIndexed(p.tampon.quads * 6, 1, 0, 0, 0);
				facesImage += p.tampon.quads;
			}
		}
	}

	/**
	 * Sous un pack de shaders : une passe par vaisseau, sa pose dans la matrice du modèle. Iris lit celle de la pile au début de
	 * chaque passe (normales), le programme du pack lit celle de l'uniforme (positions) : il faut les deux.
	 */
	private static void dessinerPack(Lot l) {
		RenderSystem.AutoStorageIndexBuffer suite = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		GpuBuffer index = suite.getBuffer(l.plusGrand * 6);
		for (int a, de = 0; de < l.pieces.size(); de = a) {
			Matrix4f place = l.pieces.get(de).pose;
			for (a = de + 1; a < l.pieces.size() && l.pieces.get(a).pose == place; a++) {}
			RenderSystem.getModelViewStack().pushMatrix().mul(place);
			try (RenderPass r = passe(l, RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy()))) {
				r.setIndexBuffer(index, suite.type());
				for (Piece p : l.pieces.subList(de, a)) {
					l.pack.lier(r, p.tampon.carte(), p.tampon.habit.couleurs, p.tampon.habit.lumieres);
					r.drawIndexed(p.tampon.quads * 6, 1, 0, 0, 0);
					p.tampon.habit.engage = false;
					facesImage += p.tampon.quads;
				}
			} finally {
				RenderSystem.getModelViewStack().popMatrix();
			}
		}
	}

	private static RenderPass passe(Lot l, GpuBufferSlice matrices) {
		RenderTarget cible = l.type.outputTarget().getRenderTarget();
		GpuTextureView couleur = RenderSystem.outputColorTextureOverride, profondeur = RenderSystem.outputDepthTextureOverride;
		if (couleur == null) couleur = cible.getColorTextureView();
		if (!cible.useDepth) profondeur = null;
		else if (profondeur == null) profondeur = cible.getDepthTextureView();
		RenderPass r = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Smooth ships", couleur, Optional.empty(), profondeur, OptionalDouble.empty());
		r.setPipeline(l.programme);
		var cadre = l.type.scissorState();
		if (cadre.enabled()) r.enableScissor(cadre.x(), cadre.y(), cadre.width(), cadre.height());
		RenderSystem.bindDefaultUniforms(r);
		r.setUniform("DynamicTransforms", matrices);
		for (PreparedRenderType.Texture t : l.type.textures()) r.bindTexture(t.name(), t.textureView(), t.sampler());
		return r;
	}

	private static long recritsAvant;

	public static void finImage() {
		for (Lot l : lots.values()) if (l.pack != null) for (Piece p : l.pieces) p.tampon.habit.engage = false;
		lots.clear();
		attendu = null;
		dessin = null;
		type = null;
		if (etats != null) etats.endFrame();
		if (!Reglages.actif) oublier();
		ClientLevel ici = Minecraft.getInstance().level;
		boolean pack = Packs.actif();
		if (pack) pannePack = raisons.containsKey(PACKS) || raisons.containsKey(Packs.nom());
		String qui = !Reglages.actif || (pack ? pannePack || !Packs.accepte() : panne) ? "" : pack ? Packs.nom() : JEU;
		Memoire.finImage(!qui.equals(etait) || ici != monde); // autre shader, autre monde ou retour au menu : rien de l'ancien ne resservira
		Loin.finImage(Balance.coupe() ? "" : qui); // pendant la comparaison, Horizon reprend ses vaisseaux
		RuntimeException lent = Balance.finImage(qui, ici, tempsImage, facesVues);
		if (lent != null) tomber(lent, qui);
		Voie.finImage(qui, Habit.recrits - recritsAvant);
		if (ici != null) Packs.sansPack(() -> Temoin.finImage(disposition, e -> tomber(e, JEU), e -> tomber(e, PACKS)));
		Rapport.finImage();
		temps += tempsImage;
		faces += facesImage;
		tempsImage = facesImage = facesVues = 0;
		monde = ici;
		etait = qui;
		if (JOURNAL) journal();
		recritsAvant = Habit.recrits;
	}

	private static void journal() {
		images++;
		long t = System.nanoTime();
		if (t - depuis < 1_000_000_000L) return;
		SmoothShips.LOG.info(String.format(java.util.Locale.ROOT, "SHIPS by=%s failed=%b/%b far=%b | %d frames, %.2f ms/frame here, %d faces/frame, %d buffers, %.1f MB, %d created, %d vertices recoloured/frame (%d twice)",
			etait.isEmpty() ? "none" : etait, panne, pannePack, Loin.actif(), images, temps / 1e6 / images, faces / images, Memoire.nombre(), Memoire.octets() / 1048576.0, Memoire.crees, Habit.recrits / images, Habit.doubles));
		depuis = t;
		images = faces = Memoire.crees = 0;
		Habit.recrits = Habit.doubles = 0;
		temps = 0;
	}
}
