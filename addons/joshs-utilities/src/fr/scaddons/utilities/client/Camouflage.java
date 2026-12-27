package fr.scaddons.utilities.client;
import com.mojang.blaze3d.*;
import com.mojang.blaze3d.buffers.*;
import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.*;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.*;
import com.spacecraft.client.compat.ShaderPacks;
import com.spacecraft.client.render.ship.*;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.utilities.Utilities;
import fr.scaddons.utilities.client.mixin.Maille;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.joml.*;

/**
 * Camouflage « optique » : le vaisseau n'est plus dessiné normalement. Après le monde : (1) copie de l'image, (2) sa coque dans un masque
 * (normale + distance, cachée par le relief), (3) l'image est redessinée déformée à cet endroit, bords éclairés. Rien pendant le rendu
 * du monde : un pack Iris a déjà fini son image. La coque est envoyée UNE fois à la carte graphique, pas à chaque image.
 */
public final class Camouflage {
    public interface Porteur { Etat ju$camo(); void ju$camo(Etat e); }
    /** avance 0 = visible, 1 = camouflé ; axe et bornes : sens de l'onde */
    public record Etat(float avance, int axe, float debut, float longueur) { }
    private record Vu(ShipSectionMesh maille, Matrix4f vue, Etat etat) { }
    private static final class Tampon { GpuBuffer sommets; int quads; long vu; }

    static final float DUREE = 1.6F;
    /** vaisseau -> [instant de la commande (ns), 1 = on cache / 0 = on montre] */
    static final Map<Integer, long[]> ORDRES = new HashMap<>();
    private static final List<Vu> LISTE = new ArrayList<>();
    private static final Map<ShipSectionMesh, Tampon> TAMPONS = new IdentityHashMap<>();
    private static RenderTarget masque, decor; private static long image;

    static Identifier id(String s) { return Utilities.id(s); }
    static final RenderPipeline COQUE = RenderPipeline.builder().withBindGroupLayout(BindGroupLayouts.GLOBALS).withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
        .withLocation(id("pipeline/camo_coque")).withVertexShader(id("core/camo_coque")).withFragmentShader(id("core/camo_coque"))
        .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL)).withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
        .withCull(false).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true)).build();
    static final RenderPipeline IMAGE = RenderPipeline.builder().withBindGroupLayout(BindGroupLayouts.GLOBALS).withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
        .withLocation(id("pipeline/camo_image")).withVertexShader("core/screenquad").withFragmentShader(id("core/camo_image"))
        .withBindGroupLayout(BindGroupLayout.builder().withSampler("Decor").withSampler("Masque").build())
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build();

    /** cacher : ce que dit le serveur. Le premier état reçu d'un vaisseau s'applique sans animation. */
    /** Vrai si le vaisseau se met à changer sous nos yeux. */
    static boolean ordre(int vaisseau, boolean cacher) { long[] o = ORDRES.get(vaisseau); if (o == null && !cacher || o != null && o[1] == (cacher ? 1 : 0)) { if (o == null) ORDRES.put(vaisseau, new long[]{System.nanoTime() - 60_000_000_000L, 0}); return false; } ORDRES.put(vaisseau, new long[]{o == null ? System.nanoTime() - 60_000_000_000L : System.nanoTime(), cacher ? 1 : 0}); return o != null || cacher; }
    static void oublier() { ORDRES.clear(); LISTE.clear(); }
    /** 0 = visible, 1 = camouflé. */
    static float avance(int vaisseau) { long[] o = ORDRES.get(vaisseau); if (o == null) return 0; float a = java.lang.Math.min(1, (System.nanoTime() - o[0]) / 1e9F / DUREE); return o[1] == 0 ? 1 - a : a; }

    public static Etat etat(ShipEntity v) {
        float a = avance(v.getId()); if (Rendu.panne) return null;
        if (a <= 0) return null;
        var cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        if (v.getWorldBounds().contains(cam)) return null;      // à bord, on voit son vaisseau normalement
        BoundingBox b = v.getStorage().bounds(); if (b == null) return null;
        boolean x = b.getXSpan() >= b.getZSpan();
        return new Etat(a, x ? 0 : 2, x ? b.minX() : b.minZ(), x ? b.getXSpan() : b.getZSpan());
    }
    /** rang d'un carreau dans l'onde (0 à 1) : position le long du vaisseau + un peu de hasard ; même calcul pour la coque normale et le masque */
    private static float rang(Etat e, float[] p, int q) {
        float c = 0, h = 0; for (int i = 0; i < 4; i++) { c += p[(q * 4 + i) * 3 + e.axe]; for (int k = 0; k < 3; k++) h += p[(q * 4 + i) * 3 + k] * (12.9898F + k * 65.233F); }
        h = Float.intBitsToFloat((Float.floatToIntBits(h) * 0x9E3779B1 >>> 9) | 0x3F800000) - 1;
        return .02F + .83F * (c / 4 - e.debut) / e.longueur + .15F * h;
    }

    /** vrai : le jeu ne dessine pas ce vaisseau */
    public static boolean soumettre(ShipRenderState s, PoseStack pile, SubmitNodeCollector c, CameraRenderState cam) {
        Etat e = ((Porteur) s).ju$camo(); if (e == null) return false;
        if (ShaderPacks.renderingShadowPass()) return true;                      // pas d'ombre d'un vaisseau camouflé
        ShipMeshSubmitter.pushLocalFrame(pile, s.rotation, s.centerOfMass);
        Matrix4f vue = new Matrix4f(cam.viewRotationMatrix).mul(pile.last().pose());
        for (var x : s.sections) LISTE.add(new Vu(x.mesh(), vue, e));
        if (e.avance < 1) {
            List<ShipRenderState.VisibleSection> reste = new ArrayList<>();
            for (var x : s.sections) reste.add(new ShipRenderState.VisibleSection(restant(x.mesh(), e), x.worldLight()));
            ShipMeshSubmitter.submitSections(reste, s.shades, pile, c, (n, q) -> { });
        }
        pile.popPose();
        return true;
    }
    private static ShipSectionMesh restant(ShipSectionMesh m, Etat e) {
        ShipLayerMesh[] r = new ShipLayerMesh[m.layers().length];
        for (int i = 0; i < r.length; i++) { if (m.layers()[i] == null) continue; Maille a = (Maille) (Object) m.layers()[i]; float[] p = a.ju$positions();
            int n = a.ju$ombres().length, k = 0; int[] g = new int[n]; for (int q = 0; q < n; q++) if (rang(e, p, q) > e.avance) g[k++] = q;
            if (k == 0) continue;
            float[] np = new float[k * 12], nu = new float[k * 8]; int[] nc = new int[k * 4], nl = new int[k * 4]; byte[] no = new byte[k];
            for (int j = 0; j < k; j++) { int q = g[j]; System.arraycopy(p, q * 12, np, j * 12, 12); System.arraycopy(a.ju$uvs(), q * 8, nu, j * 8, 8);
                System.arraycopy(a.ju$couleurs(), q * 4, nc, j * 4, 4); System.arraycopy(a.ju$lumieres(), q * 4, nl, j * 4, 4); no[j] = a.ju$ombres()[q]; }
            r[i] = Maille.ju$neuf(np, nu, nc, nl, no); }
        return new ShipSectionMesh(m.sectionKey(), r);
    }
    private static Tampon tampon(ShipSectionMesh m, Etat e) {
        Tampon t = TAMPONS.get(m); if (t != null) return t;
        t = new Tampon(); for (var l : m.layers()) if (l != null) t.quads += l.quadCount();
        if (t.quads > 0) try (ByteBufferBuilder o = ByteBufferBuilder.exactlySized(4 * t.quads * DefaultVertexFormat.POSITION_TEX.getVertexSize())) {
            BufferBuilder b = new BufferBuilder(o, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
            for (var l : m.layers()) if (l != null) { float[] p = ((Maille) (Object) l).ju$positions(); for (int q = 0; q < l.quadCount(); q++) { float r = rang(e, p, q);
                for (int v = q * 4; v < q * 4 + 4; v++) b.addVertex(p[v * 3], p[v * 3 + 1], p[v * 3 + 2]).setUv(r, 0); } }
            try (MeshData d = b.buildOrThrow()) { t.sommets = RenderSystem.getDevice().createBuffer(() -> "Camouflage", GpuBuffer.USAGE_VERTEX, d.vertexBuffer()); }
        }
        TAMPONS.put(m, t); return t;
    }

    public static void dessiner() {
        image++;
        if (image % 200 == 0) TAMPONS.values().removeIf(t -> { if (image - t.vu < 200) return false; if (t.sommets != null) t.sommets.close(); return true; });
        if (LISTE.isEmpty()) return;
        RenderTarget ecran = Minecraft.getInstance().gameRenderer.mainRenderTarget(); int l = ecran.width, h = ecran.height;
        if (masque == null || masque.width != l || masque.height != h) {
            if (masque != null) { masque.destroyBuffers(); decor.destroyBuffers(); }
            masque = new TextureTarget("Camouflage masque", l, h, false, GpuFormat.RGBA16_FLOAT); decor = new TextureTarget("Camouflage decor", l, h, false, ecran.getColorTexture().getFormat());
        }
        var dev = RenderSystem.getDevice(); float temps = (System.nanoTime() / 1000000L % 1000000L) / 1000F;
        List<DynamicUniforms.Transform> tr = new ArrayList<>(); int max = 0; List<Tampon> ts = new ArrayList<>();
        for (Vu v : LISTE) { Tampon t = tampon(v.maille, v.etat); t.vu = image; ts.add(t); max = java.lang.Math.max(max, t.quads);
            tr.add(new DynamicUniforms.Transform(v.vue, new Vector4f(v.etat.avance, temps, 0, 0), new Vector3f(), new Matrix4f())); }
        tr.add(new DynamicUniforms.Transform(new Matrix4f(), new Vector4f(1, temps, 0, 0), new Vector3f(), new Matrix4f()));
        GpuBufferSlice[] u = RenderSystem.getDynamicUniforms().writeTransforms(tr.toArray(new DynamicUniforms.Transform[0]));
        dev.createCommandEncoder().copyTextureToTexture(ecran.getColorTexture(), decor.getColorTexture(), 0, 0, 0, 0, 0, l, h);
        var ix = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS); GpuBuffer ib = max == 0 ? null : ix.getBuffer(max * 6);
        try (RenderPass p = dev.createCommandEncoder().createRenderPass(() -> "Camouflage coque", masque.getColorTextureView(), Optional.of(new Vector4f(0, 0, 0, 0)), ecran.getDepthTextureView(), OptionalDouble.empty())) {
            p.setPipeline(COQUE); RenderSystem.bindDefaultUniforms(p); if (ib != null) p.setIndexBuffer(ib, ix.type());
            for (int i = 0; i < ts.size(); i++) { Tampon t = ts.get(i); if (t.quads == 0) continue; p.setVertexBuffer(0, t.sommets.slice()); p.setUniform("DynamicTransforms", u[i]); p.drawIndexed(t.quads * 6, 1, 0, 0, 0); }
        }
        var s = RenderSystem.getSamplerCache();
        try (RenderPass p = dev.createCommandEncoder().createRenderPass(() -> "Camouflage image", ecran.getColorTextureView(), Optional.empty())) {
            p.setPipeline(IMAGE); RenderSystem.bindDefaultUniforms(p); p.setUniform("DynamicTransforms", u[ts.size()]);
            p.bindTexture("Decor", decor.getColorTextureView(), s.getClampToEdge(FilterMode.LINEAR)); p.bindTexture("Masque", masque.getColorTextureView(), s.getClampToEdge(FilterMode.NEAREST));
            p.draw(3, 1, 0, 0);
        }
        LISTE.clear();
    }
}
