package fr.scaddons.creatif.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.MapCodec;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** Lueur du cœur et arcs vers les pinces, dessinés avec l'objet ; note aussi où se trouve la lentille, d'où part le rayon. */
public final class BatonLueur implements SpecialModelRenderer<BatonLueur.Vu> {
    /** Ce que {@link BatonModele} voit du porteur, le temps de préparer l'objet (fil du rendu). */
    static @Nullable Vu courant;

    public record Vu(int joueur, boolean premiere, boolean detail, boolean porte, float ouverture, float charge) {}

    /** Mêmes nombres que baton/fabriquer.py (bouts). */
    private static final float[] PHI = {90, 210, 330};
    private static final Vector3f LENTILLE = new Vector3f(8, 25.2F, 8).div(16);

    private static Vector3f bout(int n, float o) {
        float q = n == 0 ? 0.88F : 1.0F, r = 3.8F, y = 24.3F;
        float[][] bras = {{20 + 42 * o, 4.5F * q}, {-58 + 46 * o, 3.5F * q}, {-98 + 24 * o, 1.7F}};
        for (float[] b : bras) {
            r += b[1] * (float) Math.sin(Math.toRadians(b[0]));
            y += b[1] * (float) Math.cos(Math.toRadians(b[0]));
        }
        return new Vector3f(r, 0, 0).rotateY((float) Math.toRadians(PHI[n])).add(8, y, 8).div(16);
    }

    @Override
    public void submit(@Nullable Vu vu, PoseStack pile, SubmitNodeCollector noeuds, int lumiere, int overlay, boolean reflet, int contour) {
        if (vu == null || Lueur.ombre()) return;
        Matrix4f m = new Matrix4f(pile.last().pose());
        Vector3f lentille = m.transformPosition(LENTILLE, new Vector3f());
        if (vu.porte) BatonRendu.lentille(vu.joueur, vu.premiere, lentille, m.transformDirection(new Vector3f(0, 1, 0)).normalize());
        if (vu.premiere && Lueur.mainIris()) {
            // Iris dessine la main avec les objets solides : une lueur y devient un disque opaque. BatonRendu la dessine avec le rayon.
            if (vu.porte) BatonRendu.main(vu, m);
            return;
        }
        noeuds.submitCustomGeometry(new PoseStack(), Lueur.type(), (pose, c) -> dessiner(c, vu, m));
    }

    static void dessiner(VertexConsumer c, Vu vu, Matrix4f m) {
        Vector3f lentille = m.transformPosition(LENTILLE, new Vector3f());
        float ech = m.transformDirection(new Vector3f(0, 1, 0)).length();
        Traits.lueur(c, lentille, (vu.porte ? 0.42F + 0.2F * vu.charge : 0.2F) * ech, vu.porte ? 0xA877F0 : 0xF2902C, vu.porte ? 0.8F : 0.35F);
        if (!vu.porte || !vu.detail) return;
        Random h = new Random(Util.getMillis() / 66 * 31 + vu.joueur);
        int n = vu.ouverture < 1.0F || vu.charge > 0 ? 3 : h.nextFloat() < 0.75F ? 2 : 1, d = h.nextInt(3);
        for (int i = 0; i < n; i++)
            Traits.arc(c, lentille, m.transformPosition(bout((d + i) % 3, vu.ouverture)), h, (0.26F + 0.2F * vu.charge) * ech, 0.016F * ech, 1.0F);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> c) {
        c.accept(new Vector3f(0, 0, 0));
        c.accept(new Vector3f(1, 2, 1));
    }

    @Override public @Nullable Vu extractArgument(ItemStack objet) { return courant; }

    public record Unbaked() implements SpecialModelRenderer.Unbaked<Vu> {
        public static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());
        @Override public SpecialModelRenderer<Vu> bake(SpecialModelRenderer.BakingContext c) { return new BatonLueur(); }
        @Override public MapCodec<Unbaked> type() { return CODEC; }
    }
}
