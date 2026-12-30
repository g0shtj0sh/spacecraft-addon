package fr.scaddons.creatif.client.depanneur;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.client.mixin.RenderPipelinesAccessor;
import fr.scaddons.creatif.client.mixin.RenderTypeInvoker;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Paquets.VuePanne;
import fr.scaddons.creatif.depanneur.Paquets.VuePose;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.platform.NativeImage;
import com.spacecraft.grid.construction.MultiCellBlock;
import fr.scaddons.creatif.client.mixin.SpriteContentsAccessor;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.model.geom.builders.UVPair;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Les dessins dans le monde, vus à travers les murs : boîtes, chemins et blocs à poser, pour la seule panne choisie. */
final class DepanneurMonde {
	private DepanneurMonde() {}

	private static final RenderPipeline TRAITS = pipeline("depanneur");
	private static final RenderType TYPE = RenderTypeInvoker.sca$creer("sc_creatif_depanneur", RenderSetup.builder(TRAITS).createRenderSetup());

	/** Sans test de profondeur : on voit à travers les murs. */
	private static RenderPipeline pipeline(String nom) {
		return RenderPipeline.builder(RenderPipelinesAccessor.sca$repere())
			.withLocation(Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "pipeline/" + nom))
			.withVertexShader("core/rendertype_lightning")
			.withFragmentShader("core/rendertype_lightning")
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withCull(false)
			.withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
			.build();
	}

	static final Matrix4f VUE = new Matrix4f(), PROJECTION = new Matrix4f();
	static Vec3 camera = Vec3.ZERO;
	private static long quand;
	private static MethodHandle ombre, pack;
	/** Modèles découpés, un par état ; refaits quand le jeu recharge ses modèles. */
	private static final Map<BlockState, List<Holo.Bande>> MODELES = new HashMap<>();
	private static @Nullable BlockStateModelSet charges;
	/** Bandes dessinées au plus par image : au-delà, une simple boîte. */
	private static final int BANDES_MAX = 24_000;

	/** La caméra a été relevée à cette image ou presque. */
	static boolean vu() { return DepanneurClient.maintenant() - quand < 250; }

	static void init() {
		RenderPipelinesAccessor.sca$inscrire(TRAITS);
		LevelRenderEvents.COLLECT_SUBMITS.register(DepanneurMonde::dessiner);
		if (!FabricLoader.getInstance().isModLoaded("iris")) return;
		try {
			Class<?> pipelines = Class.forName("net.irisshaders.iris.pipeline.IrisPipelines"), cle = Class.forName("net.irisshaders.iris.pipeline.programs.ShaderKey");
			pipelines.getMethod("assignPipeline", RenderPipeline.class, cle).invoke(null, TRAITS, cle.getField("BASIC_COLOR").get(null));
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object o = api.getMethod("getInstance").invoke(null);
			MethodType oui = MethodType.methodType(boolean.class);
			ombre = MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass", oui).bindTo(o);
			pack = MethodHandles.publicLookup().findVirtual(api, "isShaderPackInUse", oui).bindTo(o);
		} catch (ReflectiveOperationException | LinkageError e) {
			org.slf4j.LoggerFactory.getLogger("sc_creatif").warn("Dépanneur : Iris ne connaît pas notre dessin ({})", e.toString());
		}
	}

	private static boolean lire(@Nullable MethodHandle h) {
		try { return h != null && (boolean) h.invokeExact(); } catch (Throwable e) { return false; }
	}

	private static void dessiner(LevelRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		if (DepanneurClient.rapport == null || !DepanneurClient.actif(mc) || lire(ombre)) return;
		CameraRenderState cam = ctx.levelState().cameraRenderState;
		VUE.set(cam.viewRotationMatrix); PROJECTION.set(cam.projectionMatrix); camera = cam.pos; quand = DepanneurClient.maintenant();
		VuePanne p = DepanneurClient.montree();
		var ouvert = DepanneurClient.ouvert;
		if (p == null || DepanneurClient.enCours || mc.gui.hud.isHidden() || ouvert != null && ouvert != DepanneurClient.Ouvert.FICHE) return;
		var repere = DepanneurClient.repere(p.grille(), mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		if (repere == null) return;
		List<VuePose> poses = DepanneurClient.poses(p);
		boolean shaders = lire(pack);
		// Lu ici : la géométrie est dessinée plus tard dans l'image.
		List<Bloc> blocs = new ArrayList<>();
		for (VuePose pose : poses) {
			if (blocs.size() >= Forme.MAX) break;
			BlockState la = DepanneurClient.etat(p.grille(), pose.pos());
			if (la == null || la.isAir() || la.canBeReplaced()) blocs.add(bloc(pose));
		}
		ctx.submitNodeCollector().submitCustomGeometry(new PoseStack(), TYPE, (pose, c) -> new Trace(c, repere, camera, shaders).panne(p.formes(), blocs));
	}

	/** Un bloc à poser : toutes ses cases, leurs bandes, et la boîte qui les entoure. */
	private record Bloc(List<BlockPos> cases, List<List<Holo.Bande>> modeles, AABB boite) {}

	private static Bloc bloc(VuePose pose) {
		List<MultiCellBlock.Cell> cellules = new ArrayList<>(MultiCellBlock.secondaries(pose.etat(), pose.pos()));
		cellules.add(new MultiCellBlock.Cell(pose.pos(), pose.etat()));
		List<BlockPos> cases = new ArrayList<>();
		List<List<Holo.Bande>> modeles = new ArrayList<>();
		AABB tout = null;
		for (MultiCellBlock.Cell c : cellules) {
			var forme = c.state().getShape(EmptyBlockGetter.INSTANCE, c.pos());
			AABB b = (forme.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : forme.bounds()).move(c.pos());
			tout = tout == null ? b : tout.minmax(b);
			cases.add(c.pos());
			modeles.add(modele(c.state()));
		}
		return new Bloc(cases, modeles, tout);
	}

	/** Vide : pas de modèle dessinable (rendu à part, texture illisible), la boîte le remplace. */
	private static List<Holo.Bande> modele(BlockState etat) {
		BlockStateModelSet jeu = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		if (jeu != charges) { MODELES.clear(); charges = jeu; }
		return MODELES.computeIfAbsent(etat, e -> {
			List<Holo.Bande> l = new ArrayList<>();
			if (e.getRenderShape() != RenderShape.MODEL) return l;
			try {
				List<BlockStateModelPart> parts = new ArrayList<>();
				jeu.get(e).collectParts(RandomSource.create(42), parts);
				for (BlockStateModelPart part : parts) {
					for (Direction d : Direction.values()) for (BakedQuad q : part.getQuads(d)) face(q, l);
					for (BakedQuad q : part.getQuads(null)) face(q, l);
				}
			} catch (RuntimeException x) {
				org.slf4j.LoggerFactory.getLogger("sc_creatif").warn("Dépanneur : pas d'hologramme pour {} ({})", e, x.toString());
				l.clear();
			}
			return l;
		});
	}

	private static void face(BakedQuad q, List<Holo.Bande> sortie) {
		TextureAtlasSprite s = q.materialInfo().sprite();
		NativeImage image = ((SpriteContentsAccessor) s.contents()).sca$image();
		int l = s.contents().width(), h = s.contents().height();
		float[] p = new float[12], uv = new float[8];
		for (int i = 0; i < 4; i++) {
			Vector3fc x = q.position(i);
			p[i * 3] = x.x(); p[i * 3 + 1] = x.y(); p[i * 3 + 2] = x.z();
			uv[i * 2] = (UVPair.unpackU(q.packedUV(i)) - s.getU0()) / (s.getU1() - s.getU0()) * l;
			uv[i * 2 + 1] = (UVPair.unpackV(q.packedUV(i)) - s.getV0()) / (s.getV1() - s.getV0()) * h;
		}
		Holo.decouper(p, uv, (u, v) -> image.getPixel(Math.clamp((int) u, 0, l - 1), Math.clamp((int) v, 0, h - 1)), sortie);
	}

	/** Un dessin d'une image : points en cases de la grille, sortis relatifs à la caméra. */
	private record Trace(VertexConsumer c, DepanneurClient.Repere repere, Vec3 cam, boolean shaders) {
		private Vec3 v(double x, double y, double z) { return repere.monde(new Vec3(x, y, z)).subtract(cam); }

		void panne(List<Forme> formes, List<Bloc> blocs) {
			int reste = Forme.MAX, bandes = BANDES_MAX;
			float temps = DepanneurClient.maintenant() % 1_000_000 / 1000F;
			for (Bloc b : blocs) {
				if (reste-- <= 0) return;
				int n = 0;
				for (List<Holo.Bande> m : b.modeles) n += m.size();
				if (n == 0 || n > bandes) rayee(b.boite, temps);
				else {
					bandes -= n;
					for (int i = 0; i < b.cases.size(); i++) hologramme(b.cases.get(i), b.modeles.get(i), temps);
				}
				boite(b.boite.inflate(.015), Forme.BLEU, 0);
			}
			for (Forme f : formes) {
				if (f.genre() == Forme.Genre.BOITES) for (BlockPos b : f.cases()) {
					if (reste-- <= 0) return;
					boite(new AABB(b).inflate(.015), f.couleur(), 0x21);
				} else {
					int n = Math.min(f.cases().size(), reste);
					reste -= n;
					chemin(f.cases().subList(0, n), f.couleur(), temps);
				}
			}
		}

		private void quad(Vec3 a, Vec3 b, Vec3 d, Vec3 e, int argb) { point(a, argb); point(b, argb); point(d, argb); point(e, argb); }
		private void point(Vec3 p, int argb) { c.addVertex((float) p.x, (float) p.y, (float) p.z).setColor(teinte(argb)); }

		/**
		 * Sous un pack de shaders (vu en jeu le 29/12 devant un mur blanc) : les traits sont pleins, car Photon divise par quatre tout alpha sous 0,9
		 * et une couleur ajoutée se perd sur une coque claire. Le reste est transparent : Photon ajoute la couleur sans regarder l'alpha, BSL multiplie
		 * les deux ; la force est partagée entre couleur et alpha, qui doit dépasser 0,1.
		 */
		private int teinte(int argb) {
			if (!shaders || argb >>> 24 >= 0xf2) return argb | (shaders ? 0xff000000 : 0);
			float f = (argb >>> 24) / 255F, k = (float) Math.sqrt(f);
			return Math.round(255 * (.11F + .77F * f)) << 24 | Math.round((argb >> 16 & 255) * k) << 16 | Math.round((argb >> 8 & 255) * k) << 8 | Math.round((argb & 255) * k);
		}

		/** Le modèle du bloc en bleu transparent ; seules les faces tournées vers l'œil. */
		private void hologramme(BlockPos pos, List<Holo.Bande> bandes, float temps) {
			// La grille bouge d'un bloc : quatre points suffisent pour toute la case.
			Vec3 o = v(pos.getX(), pos.getY(), pos.getZ()), x = v(pos.getX() + 1, pos.getY(), pos.getZ()).subtract(o),
				y = v(pos.getX(), pos.getY() + 1, pos.getZ()).subtract(o), z = v(pos.getX(), pos.getY(), pos.getZ() + 1).subtract(o);
			int alpha = (int) (255 * (.62F + .18F * (float) Math.sin(temps * 4)));
			for (Holo.Bande b : bandes) {
				float[] p = b.p(), n = b.n();
				double ax = o.x + x.x * p[0] + y.x * p[1] + z.x * p[2], ay = o.y + x.y * p[0] + y.y * p[1] + z.y * p[2], az = o.z + x.z * p[0] + y.z * p[1] + z.z * p[2];
				if ((x.x * n[0] + y.x * n[1] + z.x * n[2]) * ax + (x.y * n[0] + y.y * n[1] + z.y * n[2]) * ay + (x.z * n[0] + y.z * n[1] + z.z * n[2]) * az >= 0) continue;
				float g = b.ton() / (float) (Holo.TONS - 1), h = (p[1] + p[7]) / 2;
				float raie = .75F + .25F * (.5F + .5F * (float) Math.sin(h * 19 - temps * 6));
				int argb = teinte(alpha << 24 | (int) (255 * raie * (.04F + .26F * g)) << 16 | (int) (255 * raie * (.36F + .46F * g)) << 8 | (int) (255 * raie * (.58F + .42F * g)));
				for (int i = 0; i < 12; i += 3) c.addVertex((float) (o.x + x.x * p[i] + y.x * p[i + 1] + z.x * p[i + 2]), (float) (o.y + x.y * p[i] + y.y * p[i + 1] + z.y * p[i + 2]),
					(float) (o.z + x.z * p[i] + y.z * p[i + 1] + z.z * p[i + 2])).setColor(argb);
			}
		}

		/** Trait face à la caméra ; au loin, au moins un pixel environ. */
		private void trait(Vec3 a, Vec3 b, int argb) {
			Vec3 cote = b.subtract(a).cross(a.add(b));
			double l = cote.length();
			if (l < 1e-8) return;
			cote = cote.scale(1 / l);
			Vec3 ca = cote.scale(Math.max(.012, a.length() * .0012)), cb = cote.scale(Math.max(.012, b.length() * .0012));
			quad(a.add(ca), b.add(cb), b.subtract(cb), a.subtract(ca), argb);
		}

		/** Les 8 coins dans le repère de la grille : la boîte tourne avec le vaisseau. */
		private void boite(AABB b, int couleur, int fond) {
			Vec3[] s = new Vec3[8];
			for (int i = 0; i < 8; i++) s[i] = v((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ);
			if (fond > 0) faces(s, fond << 24 | couleur);
			for (int i = 0; i < 8; i++) for (int bit = 1; bit <= 4; bit <<= 1) if ((i & bit) == 0) trait(s[i], s[i | bit], 0xff000000 | couleur);
		}

		private void faces(Vec3[] s, int argb) {
			int[][] f = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
			for (int[] q : f) quad(s[q[0]], s[q[1]], s[q[2]], s[q[3]], argb);
		}

		/** En secours : la boîte bleue rayée qui respire. */
		private void rayee(AABB b, float temps) {
			float souffle = (float) Math.sin(temps * 4) * .08F;
			int tranches = 6;
			for (int i = 0; i < tranches; i++) {
				double bas = b.minY + b.getYsize() * i / tranches, haut = b.minY + b.getYsize() * (i + 1) / tranches;
				float onde = .5F + .5F * (float) Math.sin(i * 2.6F - temps * 6);
				int a = (int) (255 * Math.clamp(.22F + .2F * onde + souffle, .12F, .6F));
				Vec3[] s = new Vec3[8];
				for (int k = 0; k < 8; k++) s[k] = v((k & 1) == 0 ? b.minX : b.maxX, (k & 2) == 0 ? bas : haut, (k & 4) == 0 ? b.minZ : b.maxZ);
				int argb = a << 24 | (onde > .5F ? 0x4dd1ff : 0x1a86bf);
				quad(s[0], s[1], s[3], s[2], argb); quad(s[4], s[5], s[7], s[6], argb); quad(s[0], s[2], s[6], s[4], argb); quad(s[1], s[3], s[7], s[5], argb);
				if (i == 0) quad(s[0], s[1], s[5], s[4], argb);
				if (i == tranches - 1) quad(s[2], s[3], s[7], s[6], argb);
			}
		}

		/** Le trait passe par le centre des cases ; les points qui courent en donnent le sens. */
		private void chemin(List<BlockPos> cases, int couleur, float temps) {
			List<Vec3> p = new ArrayList<>(cases.size());
			for (BlockPos b : cases) p.add(v(b.getX() + .5, b.getY() + .5, b.getZ() + .5));
			double long_ = 0;
			for (int i = 1; i < p.size(); i++) { trait(p.get(i - 1), p.get(i), (shaders ? 0xff000000 : 0xcc000000) | couleur); long_ += p.get(i).distanceTo(p.get(i - 1)); }
			if (long_ < .5) return;
			int n = Math.clamp((int) (long_ / 1.5), 2, 12), clair = couleur >> 1 & 0x7f7f7f | 0x808080;
			for (int i = 0; i < n; i++) {
				double u = (i / (double) n + temps * 2.2 / long_) % 1, d = u * long_;
				for (int j = 1; j < p.size(); j++) {
					double seg = p.get(j).distanceTo(p.get(j - 1));
					if (d > seg) { d -= seg; continue; }
					point(p.get(j - 1).lerp(p.get(j), seg < 1e-6 ? 0 : d / seg), clair, Math.clamp(Math.min(u * 8, (1 - u) * 8), 0, 1));
					break;
				}
			}
		}

		/** Petit carré face à la caméra, effacé tout près de l'œil. */
		private void point(Vec3 o, int couleur, double force) {
			int a = (int) (255 * Math.clamp(Math.min(force, o.length() - 1.6), 0, 1));
			if (a < 8) return;
			Vec3 d = o.cross(new Vec3(0, 1, 0));
			if (d.lengthSqr() < 1e-8) d = new Vec3(1, 0, 0);
			d = d.normalize().scale(.0375);
			Vec3 h = d.cross(o).normalize().scale(.0375);
			quad(o.add(d).add(h), o.subtract(d).add(h), o.subtract(d).subtract(h), o.add(d).subtract(h), a << 24 | couleur);
		}
	}
}
