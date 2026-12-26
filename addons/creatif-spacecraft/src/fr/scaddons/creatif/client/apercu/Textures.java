package fr.scaddons.creatif.client.apercu;

import com.mojang.blaze3d.platform.NativeImage;
import fr.scaddons.creatif.client.mixin.SpriteContentsAccessor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * Couleur moyenne et opacité des textures d'une planche, retrouvées par leur place : un maillage ne dit plus de quelle texture vient
 * une facette, seulement où elle la lit.
 */
final class Textures {
    /** La planche est découpée en {@code CASES × CASES} ; chaque case connaît les textures qui la touchent. */
    private static final int CASES = 128;
    /** Une texture est résumée en 32 × 32 points au plus. */
    private static final int POINTS = 32;

    /** Résumé d'une texture : {rouge, vert, bleu, opacité} additionnés par point, et l'opacité la plus faible. */
    private record Resume(int l, int h, float[] sommes, int[] opaciteMin) {
    }

    private final List<TextureAtlasSprite>[] places;
    private final Map<TextureAtlasSprite, Resume> resumes = new IdentityHashMap<>();

    @SuppressWarnings("unchecked")
    Textures(Collection<TextureAtlasSprite> planche) {
        places = new List[CASES * CASES];
        for (TextureAtlasSprite s : planche) {
            for (int y = place(s.getV0()); y <= place(s.getV1()); y++) {
                for (int x = place(s.getU0()); x <= place(s.getU1()); x++) {
                    int i = y * CASES + x;
                    if (places[i] == null) places[i] = new ArrayList<>();
                    places[i].add(s);
                }
            }
        }
    }

    private static int place(float t) {
        return Math.clamp((int) (t * CASES), 0, CASES - 1);
    }

    /** Texture sous le milieu de la facette {@code i}, ou null. */
    private TextureAtlasSprite sous(Facettes f, int i) {
        float u = 0, v = 0;
        for (int c = 0; c < 4; c++) {
            u += f.uv[i * 8 + c * 2] / 4;
            v += f.uv[i * 8 + c * 2 + 1] / 4;
        }
        List<TextureAtlasSprite> ici = places[place(v) * CASES + place(u)];
        if (ici != null) for (TextureAtlasSprite s : ici) if (u >= s.getU0() && u <= s.getU1() && v >= s.getV0() && v <= s.getV1()) return s;
        return null;
    }

    /** Textures dont ces facettes se servent, dans l'ordre des facettes (null : introuvable). */
    TextureAtlasSprite[] trouver(Facettes f) {
        TextureAtlasSprite[] r = new TextureAtlasSprite[f.n];
        for (int i = 0; i < f.n; i++) r[i] = sous(f, i);
        return r;
    }

    /** Résume une texture. Fil du client : le jeu peut libérer son image à un rechargement des ressources. */
    void lire(TextureAtlasSprite s) {
        if (s == null || resumes.containsKey(s)) return;
        try {
            NativeImage image = ((SpriteContentsAccessor) s.contents()).sca$image();
            int largeur = s.contents().width(), hauteur = s.contents().height();
            int l = Math.min(largeur, POINTS), h = Math.min(hauteur, POINTS);
            float[] sommes = new float[l * h * 4];
            int[] min = new int[l * h];
            Arrays.fill(min, 255);
            for (int y = 0; y < hauteur; y++) {
                for (int x = 0; x < largeur; x++) {
                    int argb = image.getPixel(x, y), a = argb >>> 24, o = y * h / hauteur * l + x * l / largeur;
                    for (int k = 0; k < 3; k++) sommes[o * 4 + k] += a * (argb >> 16 - 8 * k & 255);
                    sommes[o * 4 + 3] += a;
                    min[o] = Math.min(min[o], a);
                }
            }
            resumes.put(s, new Resume(l, h, sommes, min));
        } catch (RuntimeException e) {
            resumes.put(s, null); // image illisible : gris, et ne cache rien
        }
    }

    /** Remplit la couleur moyenne et la sorte de chaque facette ; les translucides sont à partir de {@code opaques}. */
    void colorer(Facettes f, TextureAtlasSprite[] textures, int opaques) {
        for (int i = 0; i < f.n; i++) {
            TextureAtlasSprite s = textures[i];
            float u0 = 1, u1 = 0, v0 = 1, v1 = 0;
            if (s != null) {
                for (int c = 0; c < 4; c++) {
                    float u = (f.uv[i * 8 + c * 2] - s.getU0()) / (s.getU1() - s.getU0()), v = (f.uv[i * 8 + c * 2 + 1] - s.getV0()) / (s.getV1() - s.getV0());
                    u0 = Math.min(u0, u);
                    u1 = Math.max(u1, u);
                    v0 = Math.min(v0, v);
                    v1 = Math.max(v1, v);
                }
            }
            int[] pleine = {0};
            f.moyenne[i] = moyenne(s, u0, v0, u1, v1, f.teinte[i], pleine);
            f.sorte[i] = i >= opaques ? Facettes.TRANSLUCIDE : pleine[0] == 1 ? Facettes.PLEINE : Facettes.DECOUPEE;
        }
    }

    /** Couleur moyenne d'une texture entière. */
    int moyenne(TextureAtlasSprite s, int teinte) {
        return moyenne(s, 0, 0, 1, 1, teinte, new int[1]);
    }

    /** Couleur moyenne d'un morceau de texture (de 0 à 1), fois la teinte ; {@code pleine[0]} = 1 si rien n'y est transparent. */
    private int moyenne(TextureAtlasSprite s, float u0, float v0, float u1, float v1, int teinte, int[] pleine) {
        Resume r = s == null ? null : resumes.get(s);
        float[] c = {128, 128, 128, 1};
        if (r != null) {
            int x0 = Math.clamp((int) (u0 * r.l + 0.01F), 0, r.l - 1), x1 = Math.clamp((int) Math.ceil(u1 * r.l - 0.01F), x0 + 1, r.l);
            int y0 = Math.clamp((int) (v0 * r.h + 0.01F), 0, r.h - 1), y1 = Math.clamp((int) Math.ceil(v1 * r.h - 0.01F), y0 + 1, r.h);
            float[] t = new float[4];
            int min = 255;
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    int o = y * r.l + x;
                    for (int k = 0; k < 4; k++) t[k] += r.sommes[o * 4 + k];
                    min = Math.min(min, r.opaciteMin[o]);
                }
            }
            if (t[3] > 0) c = t;
            pleine[0] = min == 255 ? 1 : 0;
        }
        int rvb = 0;
        for (int k = 0; k < 3; k++) rvb = rvb << 8 | Math.round(c[k] / c[3] * (teinte >> 16 - 8 * k & 255) / 255);
        return rvb;
    }
}
