package fr.scaddons.horizon.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.scaddons.horizon.Forme;
import fr.scaddons.horizon.client.mixin.SpriteContentsAccessor;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Maillage d'une coque, à 4 niveaux de détail (cases de 1, 2, 4, 8 blocs) : couleurs moyennes des textures,
 * faces voisines de même couleur réunies. Construit hors du fil de rendu, jamais modifié ensuite.
 */
final class Maillage {
    static final int NIVEAUX = 4;

    record Niveau(float[] sommets, float[] normales, int[] couleurs) {
        int faces() {
            return couleurs.length;
        }
    }

    final Niveau[] niveaux = new Niveau[NIVEAUX];
    final float centreX, centreY, centreZ, rayon;

    /** Aspect d'un état peint : une couleur par côté, et ses faces exactes s'il n'est pas un cube plein. */
    private static final class Aspect {
        final int[] couleurs = new int[6];
        boolean cube;
        boolean vide;
        List<BakedQuad> faces;
        int[] couleursFaces;
    }

    Maillage(Forme f) {
        centreX = f.minX() + f.tailleX() / 2F;
        centreY = f.minY() + f.tailleY() / 2F;
        centreZ = f.minZ() + f.tailleZ() / 2F;
        rayon = 0.5F * (float) Math.sqrt((double) f.tailleX() * f.tailleX() + (double) f.tailleY() * f.tailleY() + (double) f.tailleZ() * f.tailleZ());
        Aspect[] aspects = new Aspect[f.etats().length];
        BlockStateModelSet modeles = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        for (int i = 0; i < aspects.length; i++) aspects[i] = aspect(modeles, Block.stateById(f.etats()[i]), f.marques()[i]);
        niveaux[0] = fin(f, aspects);
        for (int n = 1; n < NIVEAUX; n++) niveaux[n] = grossier(f, aspects, 1 << n);
    }

    // ---- couleurs ----

    private static Aspect aspect(BlockStateModelSet modeles, BlockState etat, int marque) {
        Aspect a = new Aspect();
        int peinture = peinture(marque);
        List<BlockStateModelPart> parts = new ArrayList<>();
        modeles.get(etat).collectParts(RandomSource.create(42L), parts);
        a.cube = Block.isShapeFullBlock(etat.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        a.faces = new ArrayList<>();
        for (BlockStateModelPart p : parts) {
            a.faces.addAll(p.getQuads(null));
            for (Direction d : Direction.values()) a.faces.addAll(p.getQuads(d));
        }
        a.vide = a.faces.isEmpty();
        int defaut = teinter(moyenne(modeles.getParticleMaterial(etat).sprite(), 0, 0, 1, 1), peinture != 0 ? peinture : teinteDuBloc(etat, 0));
        a.couleursFaces = new int[a.faces.size()];
        long[][] somme = new long[6][4];
        for (int i = 0; i < a.couleursFaces.length; i++) {
            BakedQuad q = a.faces.get(i);
            int c = a.couleursFaces[i] = teinter(moyenne(q), peinture != 0 ? peinture : teinteDuBloc(etat, q.materialInfo().tintIndex()));
            long[] s = somme[q.direction().ordinal()];
            s[0] += c >> 16 & 255;
            s[1] += c >> 8 & 255;
            s[2] += c & 255;
            s[3]++;
        }
        for (int d = 0; d < 6; d++) {
            long[] s = somme[d];
            a.couleurs[d] = s[3] == 0 ? defaut : 0xFF000000 | (int) (s[0] / s[3]) << 16 | (int) (s[1] / s[3]) << 8 | (int) (s[2] / s[3]);
        }
        return a;
    }

    /** Peinture de SpaceCraft Painter dans l'entier du Core : 1-16 = teinte vanilla, 17 et plus = #RRVVBB. 0 = aucune. */
    private static int peinture(int marque) {
        int p = marque & 31;
        if (p == 0) return 0;
        if (p >= 17) return 0xFF000000 | marque >>> 6 & 0xFFFFFF;
        return 0xFF000000 | DyeColor.byId(p - 1).getTextureDiffuseColor() & 0xFFFFFF;
    }

    /** Teinte que le bloc porte dans son état (vitre peinte d'une des 16 teintes, feuillage...). 0 = aucune. */
    private static int teinteDuBloc(BlockState etat, int index) {
        BlockTintSource t = index < 0 ? null : Minecraft.getInstance().getBlockColors().getTintSource(etat, index);
        return t == null ? 0 : 0xFF000000 | t.color(etat);
    }

    private static int teinter(int c, int peinture) {
        if (peinture == 0) return c;
        return 0xFF000000 | (c >> 16 & 255) * (peinture >> 16 & 255) / 255 << 16 | (c >> 8 & 255) * (peinture >> 8 & 255) / 255 << 8 | (c & 255) * (peinture & 255) / 255;
    }

    private static int moyenne(BakedQuad q) {
        TextureAtlasSprite s = q.materialInfo().sprite();
        float u0 = 1, v0 = 1, u1 = 0, v1 = 0;
        for (int i = 0; i < 4; i++) {
            float u = (UVPair.unpackU(q.packedUV(i)) - s.getU0()) / (s.getU1() - s.getU0());
            float v = (UVPair.unpackV(q.packedUV(i)) - s.getV0()) / (s.getV1() - s.getV0());
            u0 = Math.min(u0, u);
            v0 = Math.min(v0, v);
            u1 = Math.max(u1, u);
            v1 = Math.max(v1, v);
        }
        return moyenne(s, u0, v0, u1, v1);
    }

    private static int moyenne(TextureAtlasSprite s, float u0, float v0, float u1, float v1) {
        NativeImage im = ((SpriteContentsAccessor) (Object) s.contents()).sc_horizon$image();
        int l = s.contents().width(), h = s.contents().height();
        int x0 = Math.clamp((int) (u0 * l), 0, l - 1), x1 = Math.clamp((int) Math.ceil(u1 * l), x0 + 1, l);
        int y0 = Math.clamp((int) (v0 * h), 0, h - 1), y1 = Math.clamp((int) Math.ceil(v1 * h), y0 + 1, h);
        int pas = Math.max(1, Math.max(x1 - x0, y1 - y0) / 16);
        double r = 0, g = 0, b = 0, a = 0;
        for (int y = y0; y < y1; y += pas) for (int x = x0; x < x1; x += pas) {
            int c = im.getPixel(x, y), al = c >>> 24;
            r += (c >> 16 & 255) * al;
            g += (c >> 8 & 255) * al;
            b += (c & 255) * al;
            a += al;
        }
        if (a == 0) return 0xFF808080;
        return 0xFF000000 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
    }

    // ---- géométrie ----

    private static final class Sortie {
        final FloatArrayList sommets = new FloatArrayList();
        final FloatArrayList normales = new FloatArrayList();
        final IntArrayList couleurs = new IntArrayList();

        void face(Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d, float x, float y, float z, int couleur) {
            Vector3f n = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
            if (n.lengthSquared() < 1e-9F) return;
            n.normalize();
            for (Vector3fc v : new Vector3fc[] {a, b, c, d}) {
                sommets.add(v.x() + x);
                sommets.add(v.y() + y);
                sommets.add(v.z() + z);
            }
            normales.add(n.x);
            normales.add(n.y);
            normales.add(n.z);
            couleurs.add(couleur);
        }

        Niveau fini() {
            return new Niveau(sommets.toFloatArray(), normales.toFloatArray(), couleurs.toIntArray());
        }
    }

    private static Niveau fin(Forme f, Aspect[] aspects) {
        int sx = f.tailleX(), sy = f.tailleY(), sz = f.tailleZ();
        it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap grille = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap(f.cases().length);
        grille.defaultReturnValue(-1);
        for (int i = 0; i < f.cases().length; i++) grille.put(f.cases()[i], f.palette()[i] & 0xFFFF);
        Sortie out = new Sortie();
        for (int i = 0; i < f.cases().length; i++) {
            Aspect a = aspects[f.palette()[i] & 0xFFFF];
            if (a.cube && !a.vide) continue;
            int c = f.cases()[i], x = c % sx, z = c / sx % sz, y = c / (sx * sz);
            for (int k = 0; k < a.couleursFaces.length; k++) {
                BakedQuad q = a.faces.get(k);
                out.face(q.position(0), q.position(1), q.position(2), q.position(3), x + f.minX(), y + f.minY(), z + f.minZ(), a.couleursFaces[k]);
            }
        }
        cubes(sx, sy, sz, 1, f.minX(), f.minY(), f.minZ(), f.cases(), (c, d) -> {
            int q = grille.get(c);
            return q < 0 || !aspects[q].cube || aspects[q].vide ? 0 : aspects[q].couleurs[d];
        }, out);
        return out.fini();
    }

    private static Niveau grossier(Forme f, Aspect[] aspects, int pas) {
        int sx = f.tailleX(), sz = f.tailleZ();
        int gx = (sx + pas - 1) / pas, gy = (f.tailleY() + pas - 1) / pas, gz = (sz + pas - 1) / pas;
        it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<int[]> sommes = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
        for (int i = 0; i < f.cases().length; i++) {
            Aspect a = aspects[f.palette()[i] & 0xFFFF];
            int c = f.cases()[i];
            int g = c % sx / pas + gx * (c / sx % sz / pas + gz * (c / (sx * sz) / pas));
            int[] s = sommes.computeIfAbsent(g, k -> new int[19]);
            s[18]++;
            for (int d = 0; d < 6; d++) {
                s[d * 3] += a.couleurs[d] >> 16 & 255;
                s[d * 3 + 1] += a.couleurs[d] >> 8 & 255;
                s[d * 3 + 2] += a.couleurs[d] & 255;
            }
        }
        // assez rempli pour ne pas grossir la silhouette, assez souple pour garder une aile d'un bloc
        int seuil = pas * pas / 2;
        sommes.values().removeIf(s -> s[18] < seuil);
        int[] cases = sommes.keySet().toIntArray();
        java.util.Arrays.sort(cases);
        Sortie out = new Sortie();
        cubes(gx, gy, gz, pas, f.minX(), f.minY(), f.minZ(), cases, (c, d) -> {
            int[] s = sommes.get(c);
            if (s == null) return 0;
            // couleurs arrondies : plus de faces voisines réunies
            return 0xFF000000 | arrondi(s[d * 3] / s[18]) << 16 | arrondi(s[d * 3 + 1] / s[18]) << 8 | arrondi(s[d * 3 + 2] / s[18]);
        }, out);
        return out.fini();
    }

    private static int arrondi(int v) {
        return Math.min(255, (v + 6) / 12 * 12);
    }

    private interface Couleur {
        /** Couleur de la case de ce côté, 0 si la case est vide. */
        int de(int c, int direction);
    }

    /** Faces extérieures des cases, réunies en rectangles de même couleur. */
    private static void cubes(int sx, int sy, int sz, int pas, int ox, int oy, int oz, int[] cases, Couleur couleur, Sortie out) {
        int[] taille = {sx, sy, sz}, saut = {1, sx * sz, sx}, origine = {ox, oy, oz};
        for (Direction dir : Direction.values()) {
            int d = dir.ordinal(), axe = dir.getAxis().ordinal(), u = (axe + 1) % 3, v = (axe + 2) % 3;
            boolean plus = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap faces = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
            IntArrayList ordre = new IntArrayList();
            for (int c : cases) {
                int teinte = couleur.de(c, d);
                if (teinte == 0) continue;
                int p = coord(c, axe, sx, sz) + (plus ? 1 : -1);
                if (p >= 0 && p < taille[axe] && couleur.de(c + (plus ? saut[axe] : -saut[axe]), d) != 0) continue;
                faces.put(c, teinte);
                ordre.add(c);
            }
            for (int i = 0; i < ordre.size(); i++) {
                int c = ordre.getInt(i), teinte = faces.get(c);
                if (teinte == 0) continue;
                // part du coin le plus bas du rectangle
                int c0 = c;
                while (coord(c0, u, sx, sz) > 0 && faces.get(c0 - saut[u]) == teinte) c0 -= saut[u];
                int lu = 1, lv = 1;
                while (coord(c0, u, sx, sz) + lu < taille[u] && faces.get(c0 + lu * saut[u]) == teinte) lu++;
                grandir:
                while (coord(c0, v, sx, sz) + lv < taille[v]) {
                    for (int k = 0; k < lu; k++) if (faces.get(c0 + lv * saut[v] + k * saut[u]) != teinte) break grandir;
                    lv++;
                }
                for (int b = 0; b < lv; b++) for (int k = 0; k < lu; k++) faces.put(c0 + b * saut[v] + k * saut[u], 0);
                float[] p = new float[3];
                for (int a = 0; a < 3; a++) p[a] = coord(c0, a, sx, sz) * pas + origine[a];
                if (plus) p[axe] += pas;
                Vector3f a = new Vector3f(p[0], p[1], p[2]), du = new Vector3f().setComponent(u, lu * pas), dv = new Vector3f().setComponent(v, lv * pas);
                Vector3f b = new Vector3f(a).add(du), e = new Vector3f(b).add(dv), g = new Vector3f(a).add(dv);
                if (plus) out.face(a, b, e, g, 0, 0, 0, teinte);
                else out.face(a, g, e, b, 0, 0, 0, teinte);
                if (c0 != c) i--; // la case de départ n'était peut-être pas dans ce rectangle
            }
        }
    }

    private static int coord(int c, int axe, int sx, int sz) {
        return switch (axe) {
            case 0 -> c % sx;
            case 1 -> c / (sx * sz);
            default -> c / sx % sz;
        };
    }
}
