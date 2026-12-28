package fr.scaddons.smoothships;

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
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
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
 * endroit. Le verre, le contour de la caméra et tout ce qu'on ne reconnaît pas restent au rendu d'origine.
 */
public final class Dessin {
	private static final int RANGS = 128, TAILLE = 64 + 16 + RANGS * 4;
	private static final boolean JOURNAL = Boolean.getBoolean("sc_smooth_ships.journal");
	private static final RenderPipeline PLEIN = programme("solid", false), DECOUPE = programme("cutout", true);

	/** Ce qui change d'une image à l'autre pour un vaisseau. Les ombrages sont comparés par référence : une copie par vaisseau. */
	private record Etat(Matrix4f pose, int lumiere, float[] ombrages) implements DynamicUniformStorage.DynamicUniform {
		@Override
		public void write(ByteBuffer b) {
			Std140Builder s = Std140Builder.intoBuffer(b).putMat4f(pose).putIVec4(lumiere & 65535, lumiere >>> 20 & 15, 0, 0);
			for (int i = 0; i < RANGS; i += 4) s.putVec4(ombrage(i), ombrage(i + 1), ombrage(i + 2), ombrage(i + 3));
		}

		private float ombrage(int i) { return i < ombrages.length ? ombrages[i] : 1; }
	}

	private record Piece(Memoire.Tampon tampon, int etat) {}

	/** Tout ce que nous dessinons à la place d'un dessin du jeu. */
	private static final class Lot {
		final PreparedRenderType type;
		final RenderPipeline programme;
		final List<Piece> pieces = new ArrayList<>();
		final Map<Etat, Integer> rangs = new HashMap<>();
		final List<Etat> etats = new ArrayList<>();
		int plusGrand;

		Lot(PreparedRenderType type, RenderPipeline programme) {
			this.type = type;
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
	private static boolean panne, essaye, etaitActif = true;
	private static int images, faces;
	private static long temps, depuis;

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
		if (Capture.enCours || panne || !Reglages.actif || attendu == null || tampon != attendu || Shaders.actif()) return false;
		if (maillage.quadCount() == 0) return true;
		long debut = System.nanoTime();
		try {
			if (!essaye) essayer();
			Memoire.Tampon t = Memoire.tampon(maillage, debut);
			if (t == null) return false;
			// Copies : SpaceCraft réutilise ses objets d'une image à l'autre. Une par vaisseau, partagée par toutes ses sections.
			if (!pose.equals(p)) pose = new Matrix4f(p);
			if (!Arrays.equals(ombrages, o)) ombrages = o.clone();
			Lot l = lots.computeIfAbsent(dessin, d -> new Lot(type, programme));
			Etat e = new Etat(pose, lumiere, ombrages);
			Integer rang = l.rangs.get(e);
			if (rang == null) {
				l.rangs.put(e, rang = l.etats.size());
				l.etats.add(e);
			}
			l.pieces.add(new Piece(t, rang));
			l.plusGrand = Math.max(l.plusGrand, t.quads);
			return true;
		} catch (RuntimeException | LinkageError | OutOfMemoryError e) {
			tomber(e);
			return false;
		} finally {
			temps += System.nanoTime() - debut;
		}
	}

	/** Une fois : le programme doit se compiler sur cette carte graphique avant qu'on lui confie quoi que ce soit. */
	private static void essayer() {
		if (ShipLayerMesh.SHADE_COUNT > RANGS) throw new IllegalStateException(ShipLayerMesh.SHADE_COUNT + " shade indices");
		for (RenderPipeline p : new RenderPipeline[] {PLEIN, DECOUPE})
			if (!RenderSystem.getDevice().precompilePipeline(p).isValid()) throw new IllegalStateException("shader refused by this graphics card");
		essaye = true;
	}

	private static void tomber(Throwable e) {
		panne = true;
		SmoothShips.LOG.error("Ships go back to SpaceCraft's own rendering until the game restarts", e);
	}

	public static void executer(StagedVertexBuffer.Draw d) {
		Lot l = lots.get(d);
		if (l == null) return;
		long debut = System.nanoTime();
		try {
			dessiner(l);
		} catch (RuntimeException e) {
			tomber(e);
		}
		temps += System.nanoTime() - debut;
	}

	private static void dessiner(Lot l) {
		if (etats == null) etats = new DynamicUniformStorage<>("Smooth ships", TAILLE, 64);
		GpuBufferSlice[] tranches = etats.writeUniforms(l.etats.toArray(Etat[]::new));
		RenderSystem.AutoStorageIndexBuffer suite = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		GpuBuffer index = suite.getBuffer(l.plusGrand * 6);
		RenderTarget cible = l.type.outputTarget().getRenderTarget();
		GpuTextureView couleur = RenderSystem.outputColorTextureOverride, profondeur = RenderSystem.outputDepthTextureOverride;
		if (couleur == null) couleur = cible.getColorTextureView();
		if (!cible.useDepth) profondeur = null;
		else if (profondeur == null) profondeur = cible.getDepthTextureView();
		try (RenderPass r = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Smooth ships", couleur, Optional.empty(), profondeur, OptionalDouble.empty())) {
			r.setPipeline(l.programme);
			var cadre = l.type.scissorState();
			if (cadre.enabled()) r.enableScissor(cadre.x(), cadre.y(), cadre.width(), cadre.height());
			RenderSystem.bindDefaultUniforms(r);
			r.setUniform("DynamicTransforms", l.type.dynamicTransforms());
			for (PreparedRenderType.Texture t : l.type.textures()) r.bindTexture(t.name(), t.textureView(), t.sampler());
			r.setIndexBuffer(index, suite.type());
			int etat = -1;
			for (Piece p : l.pieces) {
				if (p.etat != etat) r.setUniform("Ship", tranches[etat = p.etat]);
				r.setVertexBuffer(0, p.tampon.carte().slice());
				r.drawIndexed(p.tampon.quads * 6, 1, 0, 0, 0);
				faces += p.tampon.quads;
			}
		}
	}

	public static void finImage() {
		lots.clear();
		attendu = null;
		dessin = null;
		type = null;
		if (etats != null) etats.endFrame();
		boolean actif = Reglages.actif && !panne && !Shaders.actif();
		ClientLevel ici = Minecraft.getInstance().level;
		Memoire.finImage(etaitActif && !actif || ici != monde); // autre monde ou retour au menu : rien de l'ancien ne resservira
		monde = ici;
		etaitActif = actif;
		if (JOURNAL) journal();
	}

	private static void journal() {
		images++;
		long t = System.nanoTime();
		if (t - depuis < 1_000_000_000L) return;
		SmoothShips.LOG.info(String.format(java.util.Locale.ROOT, "SHIPS active=%b failed=%b | %d frames, %.2f ms/frame here, %d faces/frame, %d buffers, %.1f MB, %d created",
			etaitActif, panne, images, temps / 1e6 / images, faces / images, Memoire.nombre(), Memoire.octets() / 1048576.0, Memoire.crees));
		depuis = t;
		images = faces = Memoire.crees = 0;
		temps = 0;
	}

	/** Avec un pack de shaders, cette version laisse SpaceCraft dessiner. */
	private static final class Shaders {
		private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");

		static boolean actif() { return IRIS && Appel.actif(); }

		private static final class Appel {
			static boolean actif() { return IrisApi.getInstance().isShaderPackInUse(); }
		}
	}
}
