package fr.scaddons.resizer.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.scaddons.resizer.client.mixin.EcranAcces;
import fr.scaddons.resizer.client.mixin.VueAcces;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Dessine des formes du monde sur l'écran, par-dessus tout : visibles à travers la pièce, et les mêmes avec ou sans shader. */
final class Dessin2D {
    private static final float PRES = .06F;

    private final Matrix4f vue = new Matrix4f();
    final Vec3 oeil;
    final float large, haut, zoom;
    private final List<float[]> quads = new ArrayList<>();
    private final List<Integer> couleurs = new ArrayList<>();

    Dessin2D(Minecraft mc, GuiGraphicsExtractor g) {
        Camera c = mc.gameRenderer.mainCamera();
        Matrix4f tourne = c.getViewRotationMatrix(new Matrix4f()), lentille = c.getViewRotationProjectionMatrix(new Matrix4f()).mul(tourne.invert(new Matrix4f()));
        zoom = lentille.m11();
        vue.set(lentille);
        // Le balancement de la marche déplace le monde, pas l'interface : on l'ajoute pour que les flèches restent collées à la pièce.
        if (mc.options.bobView().get()) {
            PoseStack p = new PoseStack();
            ((VueAcces) mc.gameRenderer).scresizer$balancement(mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState, p);
            vue.mul(p.last().pose());
        }
        vue.mul(tourne);
        oeil = c.position();
        large = g.guiWidth();
        haut = g.guiHeight();
    }

    private Vector4f vu(Vec3 p) {
        return vue.transform(new Vector4f((float) (p.x - oeil.x), (float) (p.y - oeil.y), (float) (p.z - oeil.z), 1));
    }

    private float[] ecran(Vector4f v) {
        return new float[] {(v.x / v.w + 1) / 2 * large, (1 - v.y / v.w) / 2 * haut};
    }

    /** Place à l'écran, en points d'interface ; null si le point est derrière l'œil. */
    float[] point(Vec3 p) {
        Vector4f v = vu(p);
        return v.w < PRES ? null : ecran(v);
    }

    /** Polygone convexe, coupé devant l'œil. */
    void polygone(int couleur, Vec3... p) {
        List<float[]> r = new ArrayList<>();
        for (int i = 0; i < p.length; i++) {
            Vector4f a = vu(p[i]), b = vu(p[(i + 1) % p.length]);
            if (a.w >= PRES) r.add(ecran(a));
            if (a.w >= PRES != b.w >= PRES) r.add(ecran(a.lerp(b, (PRES - a.w) / (b.w - a.w), new Vector4f())));
        }
        plat(couleur, r);
    }

    void trait(int couleur, float epais, Vec3 a, Vec3 b) {
        Vector4f u = vu(a), v = vu(b);
        if (u.w < PRES && v.w < PRES) return;
        if (u.w < PRES) u.lerp(v, (PRES - u.w) / (v.w - u.w));
        else if (v.w < PRES) v.lerp(u, (PRES - v.w) / (u.w - v.w));
        trait(couleur, epais, ecran(u), ecran(v));
    }

    void trait(int couleur, float epais, float[] a, float[] b) {
        float dx = b[0] - a[0], dy = b[1] - a[1], n = (float) Math.hypot(dx, dy);
        if (n < 1e-3) return;
        dx *= epais / 2 / n;
        dy *= epais / 2 / n;
        plat(couleur, List.of(new float[] {a[0] - dy, a[1] + dx}, new float[] {b[0] - dy, b[1] + dx}, new float[] {b[0] + dy, b[1] - dx}, new float[] {a[0] + dy, a[1] - dx}));
    }

    /** Aire signée à l'écran : positive quand le contour tourne comme les rectangles de l'interface. */
    static float aire(List<float[]> p) {
        float s = 0;
        for (int i = 0; i < p.size(); i++) {
            float[] a = p.get(i), b = p.get((i + 1) % p.size());
            s += b[0] * a[1] - a[0] * b[1];
        }
        return s;
    }

    /** Polygone convexe déjà à l'écran. */
    void plat(int couleur, List<float[]> p) {
        if (p.size() < 3) return;
        boolean envers = aire(p) < 0;
        for (int i = 1; i + 1 < p.size(); i += 2) {
            float[] a = p.get(0), b = p.get(i), c = p.get(i + 1), d = p.get(Math.min(i + 2, p.size() - 1));
            quads.add(envers ? new float[] {a[0], a[1], d[0], d[1], c[0], c[1], b[0], b[1]} : new float[] {a[0], a[1], b[0], b[1], c[0], c[1], d[0], d[1]});
            couleurs.add(couleur);
        }
    }

    void rendre(GuiGraphicsExtractor g) {
        if (quads.isEmpty()) return;
        ((EcranAcces) g).scresizer$etat().addGuiElement(new Element(List.copyOf(quads), List.copyOf(couleurs), new Matrix3x2f(g.pose()), new ScreenRectangle(0, 0, (int) large, (int) haut)));
        quads.clear();
        couleurs.clear();
    }

    private record Element(List<float[]> quads, List<Integer> couleurs, Matrix3x2f pose, ScreenRectangle bounds) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer v) {
            for (int i = 0; i < quads.size(); i++) {
                float[] q = quads.get(i);
                for (int k = 0; k < 8; k += 2) v.addVertexWith2DPose(pose, q[k], q[k + 1]).setColor(couleurs.get(i));
            }
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public ScreenRectangle scissorArea() {
            return null;
        }
    }
}
