package fr.scaddons.utilities.client;

import com.mojang.blaze3d.*;
import com.mojang.blaze3d.buffers.*;
import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.platform.*;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.*;
import com.mojang.blaze3d.textures.*;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.space.SpaceDimensions;
import fr.scaddons.utilities.Utilities;
import java.nio.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.*;
import org.joml.*;

/**
 * Bouclier et champ de force : dessinés après le monde (donc après l'image finale d'Iris), avec sa profondeur. Les effets s'ajoutent dans une image à part,
 * un flou au quart de la taille fait leur halo, puis le tout est posé sur l'écran. Rien à voir : aucune passe. Une erreur coupe le dessin pour la partie.
 */
public final class Rendu {
    private Rendu() { }
    static boolean panne; private static final double BOUCLIER_LOIN = 512, CHAMP_LOIN = 192; private static final int TAILLE = 368;
    private static RenderTarget effet, decor, h1, h2; private static DynamicUniformStorage<Bloc> blocs;

    private static Identifier id(String s) { return Utilities.id(s); }
    private static final BindGroupLayout PARAMETRES = BindGroupLayout.builder().withUniform("Effet", UniformType.UNIFORM_BUFFER).build();
    private static final ColorTargetState AJOUTE = new ColorTargetState(Optional.of(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE)), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL), POSE = new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL);
    private static RenderPipeline.Builder base(String nom, String sommets, String image) { return RenderPipeline.builder().withBindGroupLayout(BindGroupLayouts.GLOBALS).withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(PARAMETRES).withLocation(id("pipeline/" + nom)).withVertexShader(sommets.contains("/") ? Identifier.withDefaultNamespace(sommets) : id("core/" + sommets)).withFragmentShader(id("core/" + image)).withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES); }
    private static BindGroupLayout images(String... n) { var b = BindGroupLayout.builder(); for (String s : n) b = b.withSampler(s); return b.build(); }
    private static final DepthStencilState DERRIERE = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);
    private static final RenderPipeline BOUCLIER = base("bouclier", "bouclier", "bouclier").withColorTargetState(AJOUTE).withDepthStencilState(DERRIERE).withVertexBinding(0, VertexFormat.builder(0).addAttribute("aP", GpuFormat.RGB32_FLOAT).addAttribute("aN", GpuFormat.RGB32_FLOAT).addAttribute("aC", GpuFormat.RGB32_FLOAT).addAttribute("aNC", GpuFormat.RGB32_FLOAT).addAttribute("aE", GpuFormat.RG32_FLOAT).build()).build();
    private static final RenderPipeline CHAMP = base("champ", "champ", "champ").withColorTargetState(AJOUTE).withDepthStencilState(DERRIERE).withVertexBinding(0, VertexFormat.builder(0).addAttribute("aP", GpuFormat.RGB32_FLOAT).addAttribute("aV", GpuFormat.RGBA32_FLOAT).build()).build();
    private static final RenderPipeline TRAIT = base("trait", "trait", "trait").withColorTargetState(AJOUTE).withDepthStencilState(DERRIERE).withVertexBinding(0, VertexFormat.builder(0).addAttribute("aP", GpuFormat.RGB32_FLOAT).addAttribute("aC", GpuFormat.RGBA32_FLOAT).build()).build();
    private static final RenderPipeline CONTOUR = base("contour", "contour", "contour").withColorTargetState(AJOUTE).withBindGroupLayout(images("Profondeur")).build();
    private static final RenderPipeline FLOU = base("flou", "core/screenquad", "flou").withColorTargetState(POSE).withBindGroupLayout(images("Image")).build();
    private static final RenderPipeline FIN = base("fin", "core/screenquad", "fin").withBindGroupLayout(images("Decor", "Image", "Halo")).build();

    /** Les nombres d'un dessin, dans l'ordre de effet.glsl. */
    private record Bloc(Matrix4f vue, Matrix4f inverse, float[] v) implements DynamicUniformStorage.DynamicUniform {
        @Override public void write(ByteBuffer b) { Std140Builder s = Std140Builder.intoBuffer(b).putMat4f(vue).putMat4f(inverse); for (int i = 0; i < 60; i += 4) s.putVec4(v[i], v[i + 1], v[i + 2], v[i + 3]); }
        Bloc a(int i, float... x) { System.arraycopy(x, 0, v, i, x.length); return this; }
    }
    private static final int O = 0, A = 4, B = 8, C = 12, D = 16, CHOCS = 20, FORCES = 52;

    /** Voile d'un champ sur la carte graphique, et air qui fuit. */
    static final class Maillage {
        private GpuBuffer sommets, indices, traits; private int nombre, nTraits; private ByteBuffer b, bt;
        void envoyer(Voile v) {
            if (sommets == null) { int n = (v.nx - 1) * (v.ny - 1) * 6; b = ByteBuffer.allocateDirect(v.nx * v.ny * Voile.NOMBRES * 4).order(ByteOrder.nativeOrder()); ByteBuffer i = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder());
                for (int y = 0; y < v.ny - 1; y++) for (int x = 0; x < v.nx - 1; x++) { int a = y * v.nx + x, c = a + v.nx; i.putInt(a).putInt(a + 1).putInt(c + 1).putInt(a).putInt(c + 1).putInt(c); } i.flip(); nombre = n;
                indices = RenderSystem.getDevice().createBuffer(() -> "Champ de force", GpuBuffer.USAGE_INDEX, i); sommets = RenderSystem.getDevice().createBuffer(() -> "Champ de force", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, b.capacity()); }
            b.clear(); float[] s = new float[Voile.NOMBRES]; for (int y = 0; y < v.ny; y++) for (int x = 0; x < v.nx; x++) { v.sommet(x, y, s); for (float f : s) b.putFloat(f); } b.flip(); RenderSystem.getDevice().createCommandEncoder().writeToBuffer(sommets.slice(), b);
        }
        /** L'air file vers les deux brèches puis dehors : traits fins, le temps de la déchirure. */
        void air(Effets.Champ c, float[] br, Vector3f oeil) {
            nTraits = 0; double a = c.panne() - 1.25; if (a <= 0 || a > 2.6) return; if (bt == null) bt = ByteBuffer.allocateDirect(420 * 6 * 28).order(ByteOrder.nativeOrder()); bt.clear(); float e = c.voile.demi > 5 ? 2.4F : 1; Vector3f p = new Vector3f(), q = new Vector3f(), n = new Vector3f();
            for (int i = 0; i < 420; i++) { double x = a - hasard(i) * 1.5; if (x < 0 || x > .9) continue; int k = i % 3 != 0 ? 0 : 2; float bx = br[k] + (hasard(i + 7) - .5F) * c.l * .16F, by = br[k + 1] + (hasard(i + 8) - .5F) * c.h * .3F, ax = c.l * hasard(i + 900), ay = c.h * hasard(i + 400); boolean gros = i % 4 == 0;
                file(p, x, ax, ay, bx, by, e); file(q, x + (gros ? .2 : .11), ax, ay, bx, by, e); q.sub(p, n).cross(new Vector3f(p).sub(oeil)); if (n.lengthSquared() < 1e-9F) continue; n.normalize((gros ? .06F : .012F) * e); float al = (float) ((gros ? .13 : .30) * java.lang.Math.min(1, x * 6) * (1 - x / .9));
                for (int s = 0; s < 6; s++) { Vector3f w = s < 2 || s == 4 ? p : q; float g = s == 0 || s == 2 || s == 3 ? 1 : -1; bt.putFloat(w.x + g * n.x).putFloat(w.y + g * n.y).putFloat(w.z + g * n.z).putFloat(.86F * al).putFloat(.93F * al).putFloat(al).putFloat(al * .8F); } nTraits += 6; }
            bt.flip(); if (nTraits == 0) return; if (traits == null) traits = RenderSystem.getDevice().createBuffer(() -> "Champ de force, air", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, bt.capacity()); RenderSystem.getDevice().createCommandEncoder().writeToBuffer(traits.slice(0, bt.limit()), bt);
        }
        private static void file(Vector3f p, double y, float ax, float ay, float bx, float by, float e) { double z = -4.2 + 3.2 * y + 12 * y * y, m = java.lang.Math.clamp((z + 4.2) / 4.2, 0, 1); p.set((float) (ax + (bx - ax) * m), (float) (ay + (by - ay) * m), (float) (e * z)); }
        void jeter() { if (sommets != null) { sommets.close(); indices.close(); } if (traits != null) traits.close(); sommets = indices = traits = null; }
    }
    static float hasard(int n) { double s = java.lang.Math.sin(n * 127.1 + 311.7) * 43758.5453; return (float) (s - java.lang.Math.floor(s)); }

    /** Appelé juste après le monde, avant la main. */
    public static void apresMonde(DeltaTracker d) {
        if (panne) return;
        try { Camouflage.dessiner(); dessiner(d.getGameTimeDeltaPartialTick(true)); }
        catch (Throwable e) { panne = true; Utilities.LOG.error("Les effets de bouclier, de champ et de camouflage ne peuvent pas être dessinés ici ; affichage simple jusqu'au prochain lancement", e); }
    }

    private static void dessiner(float partiel) {
        Minecraft mc = Minecraft.getInstance(); if (Effets.monde == null || Effets.monde != mc.level || Effets.BOUCLIERS.isEmpty() && Effets.CHAMPS.isEmpty()) return;
        Camera cam = mc.gameRenderer.mainCamera(); Vec3 oeil = cam.position(); Matrix4f tourne = cam.getViewRotationMatrix(new Matrix4f()); float temps = (float) (System.nanoTime() / 1_000_000L % 1_000_000L) / 1000F; List<Bloc> params = new ArrayList<>(); List<Object[]> quoi = new ArrayList<>();
        boolean espace = Effets.monde.dimension() == SpaceDimensions.SPACE; float jour = espace || !Effets.monde.dimensionType().hasSkyLight() ? 0 : 1 - java.lang.Math.min(11, Effets.monde.getSkyDarken()) / 11F;
        for (Effets.Bouclier b : Effets.BOUCLIERS.values()) {
            ShipEntity v = Effets.vaisseau(b.id); if (v == null || v.isRemoved()) continue; AABB w = v.getWorldBounds(); if (w.distanceToSqr(oeil) > BOUCLIER_LOIN * BOUCLIER_LOIN) continue;
            Formes.Peau p = Formes.peau(v); if (p == null || p.sommets == null) { if (Effets.secondes(b.naissance) < 30) b.naissance = System.nanoTime(); continue; } if (!cam.getCullFrustum().isVisible(w.inflate(8))) continue; float[] s = new float[3]; int axe = 0; for (int i = 0; i < 3; i++) { s[i] = p.max[i] - p.min[i]; if (s[i] > s[axe]) axe = i; } if (!b.visible(s[axe])) continue;
            Matrix4f vue = new Matrix4f(), inverse = new Matrix4f(); Vector3f o = repere(Effets.pose(v, partiel), oeil, tourne, vue, inverse); Bloc u = new Bloc(vue, inverse, new float[60]); b.chocs.removeIf(c -> Effets.secondes(c.t) > 1.7 && b.rupture == 0);
            for (int i = 0; i < 8; i++) { if (i >= b.chocs.size()) { u.a(CHOCS + i * 4, 0, 0, 0, -1); continue; } Effets.Bouclier.Choc c = b.chocs.get(i); if (c.place == null) c.place = p.proche(c.bloc); u.a(CHOCS + i * 4, c.place.x, c.place.y, c.place.z, (float) Effets.secondes(c.t)).a(FORCES + i, c.force); }
            if (b.valeur > 0) b.montree += (b.valeur - b.montree) * .15F; float rupture = b.rupture == 0 ? -1 : (float) Effets.secondes(b.rupture); Vector3f r = rupture < 0 ? new Vector3f() : b.depart(new Vector3f((p.min[0] + p.max[0]) / 2, p.max[1], (p.min[2] + p.max[2]) / 2));
            float voile = 1 - Camouflage.avance(b.id); if (voile <= .01F) continue;
            u.a(O, o.x, o.y, o.z, temps).a(A, b.montree, rupture, rupture >= 0 ? 1 : (float) java.lang.Math.min(1, Effets.secondes(b.naissance) / 1.9), jour).a(B, r.x, r.y, r.z, voile).a(C, axe == 0 ? 1 : 0, axe == 1 ? 1 : 0, axe == 2 ? 1 : 0, p.min[axe]).a(D, p.max[axe]);
            params.add(u); quoi.add(new Object[]{p, null});
        }
        boolean zero = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne(); Vector3d o = new Vector3d(), x = new Vector3d(), y = new Vector3d(), z = new Vector3d(); boolean contour = false;
        for (Effets.Champ c : Effets.CHAMPS.values()) {
            if (c.fini() || !c.placer(partiel, o, x, y, z)) continue; Vector3d m = new Vector3d(o).fma(c.l / 2.0, x).fma(c.h / 2.0, y); double loin = java.lang.Math.max(0, m.distance(oeil.x, oeil.y, oeil.z) - java.lang.Math.hypot(c.l, c.h) / 2); if (loin > CHAMP_LOIN) continue;
            c.avancer(partiel, o, x, y, z, loin); double g = java.lang.Math.hypot(c.l, c.h) / 2 + 3; if (!cam.getCullFrustum().isVisible(new AABB(m.x - g, m.y - g, m.z - g, m.x + g, m.y + g, m.z + g))) continue;
            Matrix4f local = new Matrix4f((float) x.x, (float) x.y, (float) x.z, 0, (float) y.x, (float) y.y, (float) y.z, 0, (float) z.x, (float) z.y, (float) z.z, 0, (float) (o.x - oeil.x), (float) (o.y - oeil.y), (float) (o.z - oeil.z), 1), vue = new Matrix4f(tourne).mul(local), inverse = vue.invert(new Matrix4f()); Vector3f e = inverse.getTranslation(new Vector3f());
            float[] br = {.34F * c.l, .60F * c.h, .80F * c.l, .30F * c.h}; if (c.aEnvoyer) { c.maillage.envoyer(c.voile); c.aEnvoyer = !c.voile.repos; } c.maillage.air(c, br, e); contour |= c.voile.act > .004F;
            params.add(new Bloc(vue, inverse, new float[60]).a(O, e.x, e.y, e.z, temps).a(A, 0, 0, c.l, c.h).a(B, c.tension(), c.vacille(temps), c.cedeMontre, c.dechirure()).a(C, br).a(D, c.voile.act, c.voile.hc, zero ? 1 : 0)); quoi.add(new Object[]{null, c});
        }
        if (params.isEmpty()) return;
        RenderTarget ecran = mc.gameRenderer.mainRenderTarget(); int l = ecran.width, h = ecran.height; cibles(ecran, l, h); if (blocs == null) blocs = new DynamicUniformStorage<>("Josh's Utilities", TAILLE, 16);
        params.add(new Bloc(new Matrix4f(), new Matrix4f(), new float[60]).a(A, 1.4F / h1.width, 0)); params.add(new Bloc(new Matrix4f(), new Matrix4f(), new float[60]).a(A, 0, 1.4F / h1.height)); GpuBufferSlice[] u = blocs.writeUniforms(params.toArray(new Bloc[0])); int n = quoi.size();
        CommandEncoder ce = RenderSystem.getDevice().createCommandEncoder(); GpuSampler doux = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), net = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        try (RenderPass p = ce.createRenderPass(() -> "Bouclier et champ", effet.getColorTextureView(), Optional.of(new Vector4f(0, 0, 0, 0)), ecran.getDepthTextureView(), OptionalDouble.empty())) {
            for (int i = 0; i < n; i++) if (quoi.get(i)[0] instanceof Formes.Peau s) { pipeline(p, BOUCLIER, u[i]); p.setVertexBuffer(0, s.sommets.slice()); p.draw(s.nombre, 1, 0, 0); }
            for (int i = 0; i < n; i++) if (quoi.get(i)[1] instanceof Effets.Champ c && c.maillage.sommets != null) { Maillage m = c.maillage; pipeline(p, CHAMP, u[i]); p.setVertexBuffer(0, m.sommets.slice()); p.setIndexBuffer(m.indices, IndexType.INT); p.drawIndexed(m.nombre, 1, 0, 0, 0); if (m.nTraits > 0) { pipeline(p, TRAIT, u[i]); p.setVertexBuffer(0, m.traits.slice()); p.draw(m.nTraits, 1, 0, 0); } }
        }
        if (contour) try (RenderPass p = ce.createRenderPass(() -> "Champ, contour", effet.getColorTextureView(), Optional.empty())) {
            for (int i = 0; i < n; i++) if (quoi.get(i)[1] instanceof Effets.Champ c && c.voile.act > .004F) { pipeline(p, CONTOUR, u[i]); p.bindTexture("Profondeur", ecran.getDepthTextureView(), net); p.draw(3, 1, 0, 0); }
        }
        flou(ce, h1, effet, u[n], doux); flou(ce, h2, h1, u[n + 1], doux); ce.copyTextureToTexture(ecran.getColorTexture(), decor.getColorTexture(), 0, 0, 0, 0, 0, l, h);
        try (RenderPass p = ce.createRenderPass(() -> "Bouclier et champ, pose", ecran.getColorTextureView(), Optional.empty())) { pipeline(p, FIN, u[n]); p.bindTexture("Decor", decor.getColorTextureView(), net); p.bindTexture("Image", effet.getColorTextureView(), net); p.bindTexture("Halo", h2.getColorTextureView(), doux); p.draw(3, 1, 0, 0); }
        blocs.endFrame();
    }
    private static void pipeline(RenderPass p, RenderPipeline r, GpuBufferSlice u) { p.setPipeline(r); RenderSystem.bindDefaultUniforms(p); p.setUniform("Effet", u); }
    private static void flou(CommandEncoder ce, RenderTarget vers, RenderTarget de, GpuBufferSlice u, GpuSampler s) { try (RenderPass p = ce.createRenderPass(() -> "Bouclier et champ, halo", vers.getColorTextureView(), Optional.empty())) { pipeline(p, FLOU, u); p.bindTexture("Image", de.getColorTextureView(), s); p.draw(3, 1, 0, 0); } }
    private static void cibles(RenderTarget ecran, int l, int h) {
        if (effet != null && effet.width == l && effet.height == h) return; for (RenderTarget t : new RenderTarget[]{effet, decor, h1, h2}) if (t != null) t.destroyBuffers(); int a = java.lang.Math.max(1, l >> 2), b = java.lang.Math.max(1, h >> 2);
        effet = new TextureTarget("Effets", l, h, false, GpuFormat.RGBA16_FLOAT); decor = new TextureTarget("Effets, decor", l, h, false, ecran.getColorTexture().getFormat()); h1 = new TextureTarget("Effets, halo 1", a, b, false, GpuFormat.RGBA16_FLOAT); h2 = new TextureTarget("Effets, halo 2", a, b, false, GpuFormat.RGBA16_FLOAT);
    }
    /** Remplit repère du vaisseau -> caméra et l'inverse ; rend la caméra dans le repère du vaisseau. */
    private static Vector3f repere(ShipTransform t, Vec3 oeil, Matrix4f tourne, Matrix4f vue, Matrix4f inverse) {
        Vector3dc p = t.position(), c = t.centerOfMass(); Quaternionf q = new Quaternionf(t.rotation()); vue.set(tourne).translate((float) (p.x() - oeil.x), (float) (p.y() - oeil.y), (float) (p.z() - oeil.z)).rotate(q).translate((float) -c.x(), (float) -c.y(), (float) -c.z()); vue.invert(inverse); return t.worldToLocal(oeil.x, oeil.y, oeil.z, new Vector3d()).get(new Vector3f());
    }
}
