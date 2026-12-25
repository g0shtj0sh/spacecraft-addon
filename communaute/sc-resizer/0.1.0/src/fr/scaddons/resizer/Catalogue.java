package fr.scaddons.resizer;

import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.shape.ArmorShape;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.content.block.armor.ArmorShapeBlock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Toutes les tranches d'armure permises (pentes et coins), orientées. Les cases que SpaceCraft sait déjà faire (pentes et coins 1×1 et 2×1)
 * restent ses propres blocs : aucun état en double. Les autres sont rangées en quatre classes de volume, un bloc par classe et par matériau,
 * parce que SpaceCraft lit le coût et la masse par bloc et non par état.
 */
public final class Catalogue {
    public static final int CLASSES = 4;
    private record Officielle(ArmorShape forme, ShapeOrientation sens) {}
    private static final Map<String, Officielle> OFFICIELLES = new HashMap<>();
    private static final Map<String, Tranche> PAR_NOM = new HashMap<>();
    private static final List<List<Tranche>> PAR_CLASSE = new ArrayList<>();

    static {
        for (ArmorShape f : ArmorShape.values()) {
            double[][][] parts = f.geometry().parts();
            if (parts.length != 1 || parts[0].length != 1) continue;
            for (ShapeOrientation o : f.canonicalOrientations()) {
                double[] h = f.geometry(o).parts()[0][0];
                int[] p = reduit(new int[] {entier(h[0]), entier(h[1]), entier(h[2]), entier(h[3])});
                OFFICIELLES.put(Tranche.nom(p[0], p[1], p[2], p[3]), new Officielle(f, o));
            }
        }
        List<Map<String, Tranche>> classes = new ArrayList<>();
        for (int i = 0; i < CLASSES; i++) classes.add(new TreeMap<>());
        for (int l = 1; l <= 8; l++) for (int h = 1; h <= 8; h++) for (int w = 1; w <= 4; w++) {
            if (w == 1 && Forme.PENTE.permise(l, h, 1)) ajouter(Forme.PENTE, l, h, 1, classes);
            if (Forme.COIN.permise(l, h, w)) ajouter(Forme.COIN, l, h, w, classes);
        }
        for (Map<String, Tranche> m : classes) PAR_CLASSE.add(List.copyOf(m.values()));
    }

    private Catalogue() {}

    private static int entier(double x) {
        return (int) Math.round(x * 4);
    }

    private static int[] reduit(int[] p) {
        int g = 0;
        for (int x : p) g = pgcd(g, Math.abs(x));
        for (int i = 0; i < 4; i++) p[i] /= g;
        return p;
    }

    private static int pgcd(int a, int b) {
        return b == 0 ? a : pgcd(b, a % b);
    }

    private static void ajouter(Forme f, int l, int h, int w, List<Map<String, Tranche>> classes) {
        for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) for (int k = 0; k < l; k++) {
            int[] p = plan(f, l, h, w, i, j, k);
            if (p == null || pleine(p)) continue;
            for (ShapeOrientation o : ShapeOrientation.values()) {
                int[] t = Tranche.tourner(p, o.rotation());
                String nom = Tranche.nom(t[0], t[1], t[2], t[3]);
                if (OFFICIELLES.containsKey(nom) || PAR_NOM.containsKey(nom)) continue;
                Tranche n = new Tranche(t[0], t[1], t[2], t[3]);
                PAR_NOM.put(nom, n);
                classes.get(classe(n)).put(nom, n);
            }
        }
    }

    public static int classe(Tranche t) {
        return Math.clamp((int) Math.ceil(t.volume * CLASSES - 1e-9) - 1, 0, CLASSES - 1);
    }

    /** Part d'un cube que coûte et pèse une classe : le milieu de son intervalle de volume. */
    public static double part(int classe) {
        return (classe + .5) / CLASSES;
    }

    /** Plan de la case (i en largeur, j en hauteur, k en longueur) d'une pièce, haut en z = 0 ; null si la case est vide. */
    static int[] plan(Forme f, int l, int h, int w, int i, int j, int k) {
        int a = f == Forme.COIN ? l * h : 0, b = f == Forme.COIN ? w * l : l, c = f == Forme.COIN ? w * h : h;
        int d = (f == Forme.COIN ? w * h * l : l * h) - a * i - b * j - c * k;
        return d <= 0 ? null : reduit(new int[] {a, b, c, d});
    }

    static boolean pleine(int[] p) {
        return Math.max(p[0], 0) + Math.max(p[1], 0) + Math.max(p[2], 0) <= p[3];
    }

    /** Le bloc qui porte ce plan : le cube ou la forme de SpaceCraft s'il en a une, sinon notre tranche. */
    static BlockState etat(ArmorMaterial m, int[] p) {
        if (pleine(p)) return ModBlocks.armorBlock(m).defaultBlockState();
        String nom = Tranche.nom(p[0], p[1], p[2], p[3]);
        Officielle o = OFFICIELLES.get(nom);
        if (o != null) return ModBlocks.armorShape(m, o.forme).defaultBlockState().setValue(ArmorShapeBlock.ORIENTATION, o.sens);
        Tranche t = PAR_NOM.get(nom);
        return ResizerMod.tranche(m, classe(t)).etat(t);
    }

    /** La pente ou le coin de SpaceCraft, tourné comme cette tranche : ce que la pipette doit prendre, pour rouvrir le réglage. */
    public static BlockState base(BlockState s) {
        TrancheBlock b = (TrancheBlock) s.getBlock();
        int[] p = TrancheBlock.tranche(s).plan();
        Forme f = p[0] != 0 && p[1] != 0 && p[2] != 0 ? Forme.COIN : Forme.PENTE;
        ArmorShape forme = f == Forme.COIN ? ArmorShape.CORNER : ArmorShape.SLOPE_1X1;
        int[] un = plan(f, 1, 1, 1, 0, 0, 0);
        for (ShapeOrientation o : forme.canonicalOrientations()) {
            int[] t = Tranche.tourner(un, o.rotation());
            if (Integer.signum(t[0]) == Integer.signum(p[0]) && Integer.signum(t[1]) == Integer.signum(p[1]) && Integer.signum(t[2]) == Integer.signum(p[2]))
                return ModBlocks.armorShape(b.materiau, forme).defaultBlockState().setValue(ArmorShapeBlock.ORIENTATION, o);
        }
        throw new IllegalStateException("tranche sans forme : " + s);
    }

    public static Tranche de(int[] p) {
        return PAR_NOM.get(Tranche.nom(p[0], p[1], p[2], p[3]));
    }

    public static List<Tranche> toutes() {
        return PAR_CLASSE.stream().flatMap(Collection::stream).toList();
    }

    /** Propriété d'état d'une classe : la tranche, par son nom. */
    static Property<Tranche> propriete(int classe) {
        return new Noms<>("tranche", Tranche.class, PAR_CLASSE.get(classe), t -> t.nom);
    }

    /** Propriété dont les valeurs sont des objets nommés, triés par nom. */
    static final class Noms<T extends Comparable<T>> extends Property<T> {
        private final List<T> valeurs;
        private final Map<String, T> noms = new HashMap<>();
        private final Map<T, Integer> rangs = new HashMap<>();
        private final java.util.function.Function<T, String> nom;

        Noms(String id, Class<T> type, List<T> valeurs, java.util.function.Function<T, String> nom) {
            super(id, type);
            this.valeurs = valeurs;
            this.nom = nom;
            for (T v : valeurs) {
                rangs.put(v, noms.size());
                noms.put(nom.apply(v), v);
            }
        }

        @Override
        public List<T> getPossibleValues() {
            return valeurs;
        }

        @Override
        public String getName(T v) {
            return nom.apply(v);
        }

        @Override
        public Optional<T> getValue(String n) {
            return Optional.ofNullable(noms.get(n));
        }

        @Override
        public int getInternalIndex(T v) {
            return rangs.getOrDefault(v, -1);
        }

        @Override
        public boolean equals(Object o) {
            return this == o || o instanceof Noms<?> n && getName().equals(n.getName()) && valeurs.equals(n.valeurs);
        }

        @Override
        public int generateHashCode() {
            return 31 * getName().hashCode() + valeurs.hashCode();
        }
    }
}
