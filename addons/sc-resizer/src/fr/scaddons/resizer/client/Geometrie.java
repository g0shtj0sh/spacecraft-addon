package fr.scaddons.resizer.client;

import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.ArmorShapeBlock;
import com.spacecraft.content.block.armor.shape.ArmorShape;
import com.spacecraft.content.block.armor.shape.ConnectedTiles;
import com.spacecraft.content.block.armor.shape.ShapeGeometry;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.armor.shape.ShapeQuads;
import com.spacecraft.registry.ModBlocks;
import fr.scaddons.resizer.Tranche;
import fr.scaddons.resizer.TrancheBlock;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Faces exactes d'une case d'armure (nos tranches, et les formes de SpaceCraft comme voisines), avec leurs arêtes au bord de la case. Deux cases se
 * raccordent quand elles ont la même arête sur le même plan : c'est ce qui donne un seul cadre autour d'une grande pièce.
 */
final class Geometrie {
    /** Arête d'une face sur un des quatre bords de son image : la case d'en face, et l'arête qu'elle doit y avoir. */
    record Lien(long voulue, int dx, int dy, int dz, boolean debut, boolean fin) {}

    static final class Face {
        final ShapeGeometry.Face face;
        final Direction bord, sens;
        final List<double[][]> quads;
        final Lien[] liens = new Lien[4];

        Face(ShapeGeometry.Face f) {
            face = f;
            bord = f.boundary();
            sens = f.nearestDirection();
            quads = ShapeQuads.quads(f.vertices(), sens);
        }
    }

    private static final Map<Object, Geometrie> CONNUES = new ConcurrentHashMap<>();
    private record Officielle(ArmorShape forme, ShapeOrientation sens) {}

    final Face[] faces;
    /** Arête → numéro de face plus un. */
    private final Long2IntOpenHashMap aretes = new Long2IntOpenHashMap();

    private Geometrie(ShapeGeometry g) {
        faces = g.faces().stream().map(Face::new).toArray(Face[]::new);
        for (int i = 0; i < faces.length; i++) {
            double[][] v = faces[i].face.vertices();
            for (int e = 0; e < v.length; e++) {
                double[] a = v[e], b = v[(e + 1) % v.length], ua = ShapeQuads.uv(a, faces[i].sens), ub = ShapeQuads.uv(b, faces[i].sens);
                for (int cote = 0; cote < 4; cote++) if (loin(ua, cote) < 1e-6 && loin(ub, cote) < 1e-6) {
                    faces[i].liens[cote] = lien(faces[i].face.normal(), a, b, ua, ub, cote);
                    aretes.put(cle(faces[i].face.normal(), a, b, 0, 0, 0), i + 1);
                }
            }
        }
    }

    /** Distance d'un point de l'image au bord haut, droit, bas ou gauche. */
    private static double loin(double[] uv, int cote) {
        return switch (cote) {
            case 0 -> uv[1];
            case 1 -> 1 - uv[0];
            case 2 -> 1 - uv[1];
            default -> uv[0];
        };
    }

    private static Lien lien(double[] n, double[] a, double[] b, double[] ua, double[] ub, int cote) {
        // Vers l'extérieur de la face, dans son plan, et un rien sous la surface : c'est là qu'est la case voisine.
        double[] s = {b[0] - a[0], b[1] - a[1], b[2] - a[2]}, dehors = {s[1] * n[2] - s[2] * n[1], s[2] * n[0] - s[0] * n[2], s[0] * n[1] - s[1] * n[0]};
        double t = Math.sqrt(dehors[0] * dehors[0] + dehors[1] * dehors[1] + dehors[2] * dehors[2]);
        int[] c = new int[3];
        for (int i = 0; i < 3; i++) c[i] = (int) Math.floor((a[i] + b[i]) / 2 + 1e-3 * dehors[i] / t - 1e-6 * n[i]);
        int avant = (cote + 3) % 4, apres = (cote + 1) % 4;
        return new Lien(cle(n, a, b, c[0], c[1], c[2]), c[0], c[1], c[2], Math.min(loin(ua, avant), loin(ub, avant)) < 1e-6,
            Math.min(loin(ua, apres), loin(ub, apres)) < 1e-6);
    }

    private static long cle(double[] n, double[] a, double[] b, int dx, int dy, int dz) {
        long ka = point(a[0] - dx, a[1] - dy, a[2] - dz), kb = point(b[0] - dx, b[1] - dy, b[2] - dz), kn = point(n[0], n[1], n[2]);
        long h = Math.min(ka, kb) * 0x9E3779B97F4A7C15L;
        h = (h ^ h >>> 32) + Math.max(ka, kb);
        h *= 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 29) + kn;
        h *= 0x165667B19E3779F9L;
        return h ^ h >>> 32;
    }

    private static long point(double x, double y, double z) {
        return (Math.round(x * 5040) & 0x1FFFFF) << 42 | (Math.round(y * 5040) & 0x1FFFFF) << 21 | Math.round(z * 5040) & 0x1FFFFF;
    }

    static Geometrie de(Tranche t) {
        return CONNUES.computeIfAbsent(t, x -> new Geometrie(ShapeGeometry.of(new double[][] {{t.a, t.b, t.c, t.d}})));
    }

    /** Géométrie d'une case d'armure quelconque ; null si ce n'en est pas une. */
    static Geometrie de(BlockState s) {
        if (s.getBlock() instanceof TrancheBlock) return de(TrancheBlock.tranche(s));
        if (s.getBlock() instanceof ArmorShapeBlock f)
            return CONNUES.computeIfAbsent(new Officielle(f.shape(), ArmorShapeBlock.orientation(s)), x -> new Geometrie(f.geometry(s)));
        return s.is(ModBlocks.LIGHT_ARMOR_BLOCK) || s.is(ModBlocks.HEAVY_ARMOR_BLOCK) ? CONNUES.computeIfAbsent(ModBlocks.LIGHT_ARMOR_BLOCK,
            x -> new Geometrie(ShapeGeometry.of(new double[0][]))) : null;
    }

    static ArmorMaterial materiau(BlockState s) {
        return s.getBlock() instanceof TrancheBlock t ? t.materiau : s.getBlock() instanceof ArmorShapeBlock f ? f.material()
            : s.is(ModBlocks.LIGHT_ARMOR_BLOCK) ? ArmorMaterial.LIGHT : s.is(ModBlocks.HEAVY_ARMOR_BLOCK) ? ArmorMaterial.HEAVY : null;
    }

    /** Géométrie de la case voisine si elle continue la même tôle, sinon null. */
    interface Voisines {
        Geometrie en(int dx, int dy, int dz);
    }

    /** Masque de la tuile raccordée d'une face : un bit par côté et par coin sans cadre, dans l'ordre de SpaceCraft. */
    int masque(int numero, Voisines v) {
        Lien[] liens = faces[numero].liens;
        Geometrie[] autre = new Geometrie[4];
        int[] face = new int[4];
        int m = 0;
        for (int c = 0; c < 4; c++) {
            if (liens[c] != null) {
                autre[c] = v == null ? null : v.en(liens[c].dx, liens[c].dy, liens[c].dz);
                face[c] = autre[c] == null ? 0 : autre[c].aretes.get(liens[c].voulue);
            }
            if (liens[c] == null || face[c] != 0) m |= 1 << 2 * c;
        }
        for (int c = 0; c < 4; c++) {
            int n = (c + 1) % 4;
            if ((m & 1 << 2 * c) != 0 && (m & 1 << 2 * n) != 0 && !borde(liens[c], autre[c], face[c], n, true, v) && !borde(liens[n], autre[n], face[n], c, false, v))
                m |= 2 << 2 * c;
        }
        return m;
    }

    /** La case raccordée de ce côté a-t-elle un cadre qui arrive dans notre coin ? */
    private static boolean borde(Lien l, Geometrie autre, int face, int cote, boolean fin, Voisines v) {
        if (l == null || face == 0) return false;
        Lien e = autre.faces[face - 1].liens[cote];
        if (e == null || !(fin ? e.fin : e.debut)) return false;
        Geometrie g = v.en(l.dx + e.dx, l.dy + e.dy, l.dz + e.dz);
        return g == null || g.aretes.get(e.voulue) == 0;
    }

    /** Notre face au bord est-elle entièrement cachée par la face d'en face ? (Deux pentes côte à côte, par exemple.) */
    boolean cachee(int numero, Geometrie voisine) {
        Direction d = faces[numero].bord;
        if (voisine == null || d == null) return false;
        for (Face f : voisine.faces) if (f.bord == d.getOpposite()) {
            for (double[] p : faces[numero].face.vertices()) if (!dedans(f.face, p[0] - d.getStepX(), p[1] - d.getStepY(), p[2] - d.getStepZ())) return false;
            return true;
        }
        return false;
    }

    private static boolean dedans(ShapeGeometry.Face f, double x, double y, double z) {
        double[][] v = f.vertices();
        double[] n = f.normal();
        for (int i = 0; i < v.length; i++) {
            double[] a = v[i], b = v[(i + 1) % v.length];
            double ex = b[0] - a[0], ey = b[1] - a[1], ez = b[2] - a[2], px = x - a[0], py = y - a[1], pz = z - a[2];
            if ((ey * pz - ez * py) * n[0] + (ez * px - ex * pz) * n[1] + (ex * py - ey * px) * n[2] < -1e-6) return false;
        }
        return true;
    }

    // --- Pour les cubes et les formes de SpaceCraft posés contre une tranche ---

    /** Arêtes entières au bord d'une face posée : tout ce qu'un cube voisin regarde pour savoir s'il continue. */
    private Set<Long> entieres() {
        Set<Long> r = new HashSet<>();
        for (Face f : faces) {
            double[][] v = f.face.vertices();
            if (f.bord != null) for (int i = 0; i < v.length; i++) {
                double[] a = v[i], b = v[(i + 1) % v.length];
                if (Math.abs(Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]) + Math.abs(b[2] - a[2]) - 1) < 1e-6 && (a[0] == b[0] ? 1 : 0) + (a[1] == b[1] ? 1 : 0) + (a[2] == b[2] ? 1 : 0) == 2)
                    r.add(cle(f.face.normal(), a, b, 0, 0, 0));
            }
        }
        return r;
    }

    private static final Map<Tranche, BlockState> PAREILLES = new ConcurrentHashMap<>();
    private static final Map<Set<Long>, Officielle> PAR_ARETES = new ConcurrentHashMap<>();

    /** Forme légère de SpaceCraft aux mêmes bords entiers que cette tranche ; l'air s'il n'y en a pas. Sert seulement aux tuiles des voisins. */
    static BlockState pareille(TrancheBlock b, Tranche t) {
        BlockState s = PAREILLES.computeIfAbsent(t, x -> {
            synchronized (PAR_ARETES) {
                if (PAR_ARETES.isEmpty()) for (ArmorShape f : ArmorShape.values()) for (ShapeOrientation o : f.canonicalOrientations())
                    PAR_ARETES.putIfAbsent(new Geometrie(f.geometry(o)).entieres(), new Officielle(f, o));
            }
            Officielle o = PAR_ARETES.get(de(t).entieres());
            return o == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : ModBlocks.armorShape(ArmorMaterial.LIGHT, o.forme).defaultBlockState().setValue(ArmorShapeBlock.ORIENTATION, o.sens);
        });
        return s.isAir() ? s : ModBlocks.armorShape(b.materiau, ((ArmorShapeBlock) s.getBlock()).shape()).withPropertiesOf(s);
    }

    static int tuile(int masque) {
        return ConnectedTiles.index(masque);
    }
}
