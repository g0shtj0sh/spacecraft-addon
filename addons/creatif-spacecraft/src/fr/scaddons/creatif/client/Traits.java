package fr.scaddons.creatif.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Random;
import org.joml.Vector3f;

/**
 * Traits lumineux face à la caméra, pour le rendu « éclair » du jeu (additif, sans texture : compatible Sodium et Iris).
 * Positions relatives à la caméra, axes du monde.
 */
final class Traits {
    private Traits() {}

    interface Largeur { float a(float u); }

    /** Une seule couleur par face (shaders) : les dégradés sont faits de bandes. */
    static boolean plat;
    private static final int BANDES = 12;

    /** Ruban le long de {@code p} ; {@code doux} : éteint sur ses deux bords, sinon plein. */
    static void ruban(VertexConsumer c, Vector3f[] p, Largeur demi, int rgb, float force, boolean doux) {
        int n = p.length, a = alpha(force);
        if (a == 0) return;
        Vector3f d = new Vector3f(), g = new Vector3f(), g1 = new Vector3f(), dr = new Vector3f(), dr1 = new Vector3f();
        for (int i = 0; i < n; i++) {
            d.set(p[Math.min(n - 1, i + 1)]).sub(p[Math.max(0, i - 1)]).cross(-p[i].x, -p[i].y, -p[i].z);
            float l = d.length();
            d.mul(l < 1.0e-6F ? 0.0F : demi.a(i / (n - 1.0F)) / l);
            g1.set(p[i]).add(d);
            dr1.set(p[i]).sub(d);
            if (i > 0) {
                if (doux) {
                    quad(c, g, p[i - 1], p[i], g1, rgb, 0, a);
                    quad(c, dr, p[i - 1], p[i], dr1, rgb, 0, a);
                } else {
                    quad(c, g, dr, dr1, g1, rgb, a, a);
                }
            }
            g.set(g1);
            dr.set(dr1);
        }
    }

    /** Deux faces : le tri des faces cachées du jeu en garde une. {@code ab} : force de a et d, {@code bb} : de b et c. */
    private static void quad(VertexConsumer v, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, int ab, int bb) {
        if (plat && ab != bb) {
            Vector3f a0 = a, d0 = d;
            for (int i = 0; i < BANDES; i++) {
                float u = (i + 1.0F) / BANDES;
                Vector3f a1 = new Vector3f(a).lerp(b, u), d1 = new Vector3f(d).lerp(c, u);
                int m = Math.round(ab + (bb - ab) * (i + 0.5F) / BANDES);
                quad(v, a0, a1, d1, d0, rgb, m, m);
                a0 = a1;
                d0 = d1;
            }
            return;
        }
        point(v, a, rgb, ab); point(v, b, rgb, bb); point(v, c, rgb, bb); point(v, d, rgb, ab);
        point(v, d, rgb, ab); point(v, c, rgb, bb); point(v, b, rgb, bb); point(v, a, rgb, ab);
    }

    static void point(VertexConsumer v, Vector3f p, int rgb, int a) {
        v.addVertex(p.x, p.y, p.z).setColor(plat ? shader(rgb, a / 255.0F) : a << 24 | rgb);
    }

    /**
     * Photon ajoute la couleur sans regarder l'alpha (qui assombrit le fond et doit dépasser 0,1) ; BSL multiplie les deux.
     * La force est donc partagée entre la couleur et l'alpha.
     */
    private static int shader(int rgb, float f) {
        float k = (float) Math.sqrt(f);
        int a = Math.round(255 * (0.11F + 0.77F * f));
        return a << 24 | Math.round((rgb >> 16 & 255) * k) << 16 | Math.round((rgb >> 8 & 255) * k) << 8 | Math.round((rgb & 255) * k);
    }

    private static int alpha(float force) {
        return Math.clamp(Math.round(force * 255.0F), 0, 255);
    }

    /** Lueur ronde, éteinte sur son bord. */
    static void lueur(VertexConsumer c, Vector3f o, float rayon, int rgb, float force) {
        int a = alpha(force), n = 14;
        if (a == 0) return;
        Vector3f u = o.absolute(new Vector3f()).y > 0.9F * o.length() ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        u.cross(o).normalize(rayon);
        Vector3f w = new Vector3f(o).normalize().cross(u), av = null;
        for (int i = 0; i <= n; i++) {
            double t = Math.PI * 2 * i / n;
            Vector3f q = new Vector3f(o).fma((float) Math.cos(t), u).fma((float) Math.sin(t), w);
            if (av != null) quad(c, av, o, o, q, rgb, 0, a);
            av = q;
        }
    }

    /** Petit arc électrique : fil clair et halo violet, ligne brisée tirée de {@code h}. */
    static void arc(VertexConsumer c, Vector3f a, Vector3f b, Random h, float ecart, float demi, float force) {
        Vector3f[] p = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            p[i] = new Vector3f(a).lerp(b, i / 7.0F);
            if (i > 0 && i < 7) p[i].add((h.nextFloat() - 0.5F) * ecart, (h.nextFloat() - 0.5F) * ecart, (h.nextFloat() - 0.5F) * ecart);
        }
        ruban(c, p, u -> demi * 3.4F, 0x7A45E0, 0.55F * force, true);
        ruban(c, p, u -> demi, 0xE6D4FF, force, false);
    }
}
