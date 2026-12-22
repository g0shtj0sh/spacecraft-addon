package fr.scaddons.peinture.client;

import fr.scaddons.peinture.Painter;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

/**
 * Vaisseaux : regroupe les faces peintes voisines d'une section en grandes faces, juste avant que SpaceCraft ne la range.
 * SpaceCraft recalcule chaque face de vaisseau à chaque image : c'est leur NOMBRE qui coûte.
 * Ne regroupe que des faces d'un bloc entier, dans le même plan, de même texture et même couleur, dont la lumière et l'ombre d'angle ne
 * changent pas dans le sens du regroupement : le dégradé obtenu est exactement le même. Le reste n'est pas touché.
 * Le motif couvre 2 blocs ; « <texture>_g » le répète sur 4, d'où des carrés de 4x4 blocs au plus.
 */
public final class Fusion {
    /** 0 = rien, 1 = dessus (reflets, rouille…), 2 = base, 3 = les deux. -Dsc_painter.fusion=0 pour couper. */
    public static volatile int niveau = Integer.getInteger("sc_painter.fusion", 3);

    /** Côté maximal d'une grande face, en blocs (2 ou 4). */
    public static volatile int taille = Integer.getInteger("sc_painter.fusion.taille", 4);
    /** Faces fines dans la passe d'ombres des shaders, voir {@link #pourOmbres}. */
    public static volatile boolean ombresFines = !Boolean.getBoolean("sc_painter.ombres.grandes");
    private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");

    /** Une grande face de base dépasse d'un demi-millième de bloc : sans cela, un pixel du fond peut percer là où elle touche des petites. */
    private static final float RECOUVREMENT = 1 / 2048f;
    private static final float TOLERANCE = .01f;
    /** Texture -> sa version de 4 blocs. Clés faibles : l'atlas en crée de nouvelles à chaque rechargement des ressources. */
    private static final Map<TextureAtlasSprite, Optional<TextureAtlasSprite>> GRANDES = Collections.synchronizedMap(new WeakHashMap<>());

    /** Faces qui peuvent se toucher sans couture. couleurs et lumières : aux 4 coins (bit 0 = côté haut de a, bit 1 = de b). */
    private record Cle(TextureAtlasSprite texture, byte ombre, int normale, long plan, int ordre, int c0, int c1, int c2, int c3, int l0, int l1, int l2, int l3) {
        boolean lelongA() {
            return c0 == c1 && c2 == c3 && l0 == l1 && l2 == l3;
        }

        boolean lelongB() {
            return c0 == c2 && c1 == c3 && l0 == l2 && l1 == l3;
        }
    }

    /** Faces d'un plan, rangées par case. a et b : première case, multiple de 16 (une section). */
    private static final class Plan {
        final int[] faces = new int[256];
        final boolean base;
        int a, b, nombre;

        Plan(boolean base) {
            this.base = base;
            Arrays.fill(faces, -1);
        }
    }

    private Fusion() {}

    /** Texture de cette face si elle peut être regroupée, sinon null. */
    public static TextureAtlasSprite texture(BakedQuad q) {
        BakedQuad.MaterialInfo i = q.materialInfo();
        int bit = i.layer() == ChunkSectionLayer.CUTOUT ? 1 : i.layer() == ChunkSectionLayer.SOLID ? 2 : 0; // jamais les vitres : leur ordre compte
        if ((niveau & bit) == 0) return null;
        Identifier id = i.sprite().contents().name();
        return id.getNamespace().equals(Painter.MOD_ID) && id.getPath().startsWith("block/materiau/") ? i.sprite() : null;
    }

    /** Les listes sont celles d'une couche en construction : 12 positions, 8 coordonnées de texture, 4 couleurs, 4 lumières et 1 ombre par face. */
    public static void regrouper(FloatArrayList positions, FloatArrayList uvs, IntArrayList couleurs, IntArrayList lumieres, ByteArrayList ombres,
                                 List<TextureAtlasSprite> textures) {
        int n = ombres.size();
        if (textures.size() != n || n < 2) return; // un autre mod ajoute des faces à sa façon : ne rien toucher
        float[] p = positions.elements(), uv = uvs.elements();
        int[] c = couleurs.elements(), l = lumieres.elements();
        Map<Cle, Plan> plans = new HashMap<>();
        for (int q = 0; q < n; q++) if (textures.get(q) != null) ranger(plans, q, textures.get(q), p, uv, c, l, ombres.getByte(q));

        boolean[] retirees = new boolean[n];
        int gain = 0;
        for (Map.Entry<Cle, Plan> e : plans.entrySet()) if (e.getValue().nombre > 1) gain += fusionner(e.getKey(), e.getValue(), p, uv, retirees);
        if (gain == 0) return;
        int k = 0;
        byte[] o = ombres.elements();
        for (int q = 0; q < n; q++) {
            if (retirees[q]) continue;
            if (k != q) {
                System.arraycopy(p, q * 12, p, k * 12, 12);
                System.arraycopy(uv, q * 8, uv, k * 8, 8);
                System.arraycopy(c, q * 4, c, k * 4, 4);
                System.arraycopy(l, q * 4, l, k * 4, 4);
                o[k] = o[q];
            }
            k++;
        }
        positions.size(k * 12);
        uvs.size(k * 8);
        couleurs.size(k * 4);
        lumieres.size(k * 4);
        ombres.size(k);
    }

    /** Faces d'une couche avant regroupement, pour la passe d'ombres. */
    public record Faces(float[] positions, float[] uvs, int[] couleurs, int[] lumieres, byte[] ombres) {}

    /**
     * Les shaders déforment la carte des ombres aux SOMMETS (plus fine près du joueur) : entre les 4 coins d'une grande face la profondeur est
     * fausse, elle se fait de l'ombre à elle-même et des taches rondes apparaissent. La passe d'ombres garde donc les faces d'un bloc, sans le
     * dessus (reflets, rouille…) : posé sur la base, il n'a pas d'ombre à lui. À appeler avant {@link #regrouper} ; null si rien à garder.
     */
    public static Faces pourOmbres(FloatArrayList positions, FloatArrayList uvs, IntArrayList couleurs, IntArrayList lumieres, ByteArrayList ombres,
                                   List<TextureAtlasSprite> textures) {
        int n = ombres.size(), k = 0;
        if (!IRIS || textures.size() != n) return null;
        for (TextureAtlasSprite s : textures) if (s == null || estBase(s)) k++;
        Faces f = new Faces(new float[k * 12], new float[k * 8], new int[k * 4], new int[k * 4], new byte[k]);
        k = 0;
        for (int q = 0; q < n; q++) {
            if (textures.get(q) != null && !estBase(textures.get(q))) continue;
            System.arraycopy(positions.elements(), q * 12, f.positions, k * 12, 12);
            System.arraycopy(uvs.elements(), q * 8, f.uvs, k * 8, 8);
            System.arraycopy(couleurs.elements(), q * 4, f.couleurs, k * 4, 4);
            System.arraycopy(lumieres.elements(), q * 4, f.lumieres, k * 4, 4);
            f.ombres[k++] = ombres.getByte(q);
        }
        return f;
    }

    private static void ranger(Map<Cle, Plan> plans, int q, TextureAtlasSprite s, float[] p, float[] uv, int[] c, int[] l, byte ombre) {
        int i = q * 12;
        Vector3f n = new Vector3f(p[i + 6] - p[i], p[i + 7] - p[i + 1], p[i + 8] - p[i + 2])
            .cross(p[i + 9] - p[i + 3], p[i + 10] - p[i + 4], p[i + 11] - p[i + 5]).normalize();
        if (!n.isFinite()) return;
        Profil.Projection t = Profil.Projection.de(n.x, n.y, n.z);
        float a0 = Float.MAX_VALUE, a1 = -Float.MAX_VALUE, b0 = a0, b1 = a1;
        for (int v = 0; v < 4; v++) {
            float a = t.su() * p[i + v * 3 + t.axeU()], b = t.sv() * p[i + v * 3 + t.axeV()];
            a0 = Math.min(a0, a);
            a1 = Math.max(a1, a);
            b0 = Math.min(b0, b);
            b1 = Math.max(b1, b);
        }
        int a = Math.round(a0), b = Math.round(b0);
        if (loin(a0, a) || loin(a1, a + 1) || loin(b0, b) || loin(b1, b + 1)) return; // pas un bloc entier
        int demiU = Math.floorMod(a, 2), demiV = Math.floorMod(b, 2), ordre = 0, vus = 0;
        int[] cc = new int[4], ll = new int[4];
        for (int v = 0; v < 4; v++) {
            boolean ha = t.su() * p[i + v * 3 + t.axeU()] > a0 + .5f, hb = t.sv() * p[i + v * 3 + t.axeV()] > b0 + .5f;
            // la texture doit suivre la position du bloc : même moitié, même sens
            if (hors(uv[q * 8 + v * 2], s.getU0(), s.getU1(), demiU, ha) || hors(uv[q * 8 + v * 2 + 1], s.getV0(), s.getV1(), demiV, hb)) return;
            int coin = (ha ? 1 : 0) | (hb ? 2 : 0);
            vus |= 1 << coin;
            ordre |= coin << v * 2;
            cc[coin] = c[q * 4 + v];
            ll[coin] = l[q * 4 + v];
        }
        if (vus != 15) return; // triangle
        float d = n.x * p[i] + n.y * p[i + 1] + n.z * p[i + 2];
        int normale = arrondi(n.x) << 20 | arrondi(n.y) << 10 | arrondi(n.z);
        Cle cle = new Cle(s, ombre, normale, Math.round(d * 997. + .3), ordre, cc[0], cc[1], cc[2], cc[3], ll[0], ll[1], ll[2], ll[3]);
        if (!cle.lelongA() && !cle.lelongB()) return;
        Plan plan = plans.computeIfAbsent(cle, x -> new Plan(estBase(x.texture)));
        if (plan.nombre == 0) {
            plan.a = a & ~15;
            plan.b = b & ~15;
        }
        int x = a - plan.a, y = b - plan.b;
        if ((x | y) >> 4 != 0 || plan.faces[y * 16 + x] >= 0) return; // hors de la section, ou case déjà prise
        plan.faces[y * 16 + x] = q;
        plan.nombre++;
    }

    private static boolean estBase(TextureAtlasSprite s) {
        return !s.contents().name().getPath().endsWith("_r");
    }

    private static boolean loin(float x, int cible) {
        return Math.abs(x - cible) > TOLERANCE;
    }

    private static int arrondi(float x) {
        return Math.round(x * 101 + .3f) + 128;
    }

    /** Coordonnée hors du bout attendu de sa moitié de texture (à 2 pixels près : PeintModel rentre un peu les bords). */
    private static boolean hors(float uv, float debut, float fin, int moitie, boolean haut) {
        float x = (uv - debut) / (fin - debut) * 2 - moitie;
        return Math.abs(x - (haut ? 1 : 0)) > .07f;
    }

    /** Découpe un plan en rectangles, sans dépasser une répétition de la texture. Rend le nombre de faces retirées. */
    private static int fusionner(Cle cle, Plan plan, float[] p, float[] uv, boolean[] retirees) {
        TextureAtlasSprite grande = GRANDES.computeIfAbsent(cle.texture, Fusion::chercher).orElse(null);
        int pas = grande == null ? 2 : taille, gain = 0;
        for (int fb = 0; fb < 16; fb += pas) for (int fa = 0; fa < 16; fa += pas) {
            for (int b = fb; b < fb + pas; b++) for (int a = fa; a < fa + pas; a++) {
                if (plan.faces[b * 16 + a] < 0) continue;
                int large = 1, haut = 1;
                if (cle.lelongA()) while (a + large < fa + pas && plan.faces[b * 16 + a + large] >= 0) large++;
                if (cle.lelongB()) while (b + haut < fb + pas && pleine(plan, a, b + haut, large)) haut++;
                if (large * haut > 1) {
                    grandir(cle, plan, a, b, large, haut, grande, p, uv);
                    gain += large * haut - 1;
                }
                int garde = plan.faces[b * 16 + a];
                for (int y = b; y < b + haut; y++) for (int x = a; x < a + large; x++) {
                    int q = plan.faces[y * 16 + x];
                    plan.faces[y * 16 + x] = -1;
                    if (q != garde) retirees[q] = true;
                }
            }
        }
        return gain;
    }

    private static boolean pleine(Plan plan, int a, int b, int large) {
        for (int x = a; x < a + large; x++) if (plan.faces[b * 16 + x] < 0) return false;
        return true;
    }

    /** La face de la case (a, b) prend les coins des faces d'angle du rectangle. Couleurs et lumières : les mêmes par construction. */
    private static void grandir(Cle cle, Plan plan, int a, int b, int large, int haut, TextureAtlasSprite grande, float[] p, float[] uv) {
        TextureAtlasSprite s = cle.texture;
        boolean petite = grande == null || a % 2 + large <= 2 && b % 2 + haut <= 2; // tient dans une répétition du motif
        float[] np = new float[12], nuv = new float[8];
        int[] sommet = new int[4]; // coin -> numéro de sommet
        for (int v = 0; v < 4; v++) {
            int coin = cle.ordre >> v * 2 & 3, x = (coin & 1) != 0 ? a + large - 1 : a, y = (coin & 2) != 0 ? b + haut - 1 : b;
            int q = plan.faces[y * 16 + x];
            sommet[coin] = v;
            System.arraycopy(p, q * 12 + v * 3, np, v * 3, 3);
            float u = uv[q * 8 + v * 2], w = uv[q * 8 + v * 2 + 1];
            nuv[v * 2] = petite ? u : agrandir(u, s.getU0(), s.getU1(), grande.getU0(), grande.getU1(), x);
            nuv[v * 2 + 1] = petite ? w : agrandir(w, s.getV0(), s.getV1(), grande.getV0(), grande.getV1(), y);
        }
        if (plan.base) {
            ecarter(np, sommet, 1, large);
            ecarter(np, sommet, 2, haut);
        }
        int q = plan.faces[b * 16 + a];
        System.arraycopy(np, 0, p, q * 12, 12);
        System.arraycopy(nuv, 0, uv, q * 8, 8);
    }

    /** De la texture de 2 blocs à celle de 4 : même pixel, dans la répétition où se trouve la case. */
    private static float agrandir(float u, float debut, float fin, float grandDebut, float grandFin, int cellule) {
        float dansMotif = (u - debut) / (fin - debut) + (cellule >> 1 & 1);
        return grandDebut + dansMotif / 2 * (grandFin - grandDebut);
    }

    /** Éloigne les deux côtés de la face l'un de l'autre, dans son plan (bit 1 : le long de a, 2 : le long de b). */
    private static void ecarter(float[] p, int[] sommet, int bit, int blocs) {
        for (int autre = 0; autre < 4; autre += bit == 1 ? 2 : 1) {
            if ((autre & bit) != 0) continue;
            int bas = sommet[autre] * 3, haut = sommet[autre | bit] * 3;
            for (int x = 0; x < 3; x++) {
                float d = (p[haut + x] - p[bas + x]) / blocs * RECOUVREMENT;
                p[bas + x] -= d;
                p[haut + x] += d;
            }
        }
    }

    private static Optional<TextureAtlasSprite> chercher(TextureAtlasSprite s) {
        Identifier id = s.contents().name().withSuffix("_g");
        if (!(Minecraft.getInstance().getTextureManager().getTexture(s.atlasLocation()) instanceof TextureAtlas atlas)) return Optional.empty();
        TextureAtlasSprite g = atlas.getSprite(id);
        return g != null && id.equals(g.contents().name()) ? Optional.of(g) : Optional.empty();
    }
}
