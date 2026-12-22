package fr.scaddons.peinture.client;

import fr.scaddons.peinture.Materiau;
import fr.scaddons.socle.verre.PaintColor;
import fr.scaddons.peinture.PaintOps;
import fr.scaddons.peinture.Peinture;
import fr.scaddons.socle.client.SocleClient;
import java.util.Arrays;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Textures connectées : une surface continue là où, juste derrière l'arête, il y a une face visible dans le même plan,
 * peinte pareil (même couleur, même matériau). Le bord disparaît ; il reste là où la surface s'arrête, angles rentrants compris.
 * Masque d'une face : 1 bit par demi-arête (Profil.Face.cotes), 1 par sommet (à partir de COINS), 2 par arête (SUITES).
 */
final class Raccord {
    /** Fin du nom de texture selon ce qui borde un quart de face. */
    static final String RIEN = "_c", COTE = "_cv", HAUT = "_ch", ANGLE = "_cvh", CREUX = "_ci";

    private Raccord() {}

    /** Couleur qui sert à comparer deux vitres : leur marque (couleur exacte), sinon leur état. */
    private static int couleurVitre(BlockState s, int marques) {
        int c = Peinture.argb(marques);
        return c != -1 ? c : s.getValue(PaintColor.PROPERTY).argb();
    }

    /** Les 27 cases autour d'un bloc, chacune lue au plus une fois. Une par fil de maillage, réutilisée d'un bloc à l'autre. */
    static final class Voisinage {
        private static final ThreadLocal<Voisinage> PAR_FIL = ThreadLocal.withInitial(Voisinage::new);

        private final BlockState[] etats = new BlockState[27];
        /** Profil du voisin s'il est peint pareil, sinon DIFFERENT ; null = pas encore cherché. */
        private final Object[] profils = new Object[27];
        private static final Object DIFFERENT = new Object();
        private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        private BlockAndTintGetter vue;
        private int x, y, z, couleur;
        private boolean vitre;
        private Materiau materiau;

        static Voisinage de(BlockAndTintGetter vue, BlockPos pos, BlockState etat, int marques) {
            Voisinage v = PAR_FIL.get();
            v.vue = vue;
            v.x = pos.getX();
            v.y = pos.getY();
            v.z = pos.getZ();
            v.vitre = PaintOps.vitreNous(etat);
            v.couleur = v.vitre ? couleurVitre(etat, marques) : Peinture.argb(marques);
            v.materiau = Peinture.materiau(marques);
            return v;
        }

        /** À appeler à la fin : la vue ne doit pas survivre au maillage. */
        void rendre() {
            vue = null;
            Arrays.fill(etats, null);
            Arrays.fill(profils, null);
        }

        private static int index(int dx, int dy, int dz) {
            return dx + 1 + (dy + 1) * 3 + (dz + 1) * 9;
        }

        private BlockState etat(int dx, int dy, int dz) {
            if (Math.abs(dx) > 1 || Math.abs(dy) > 1 || Math.abs(dz) > 1) return vue.getBlockState(p.set(x + dx, y + dy, z + dz));
            int i = index(dx, dy, dz);
            BlockState s = etats[i];
            return s != null ? s : (etats[i] = vue.getBlockState(p.set(x + dx, y + dy, z + dz)));
        }

        /** Profil du voisin s'il est peint pareil, sinon null. */
        private Profil pareil(int dx, int dy, int dz) {
            int i = index(dx, dy, dz);
            Object r = profils[i];
            if (r == null) {
                BlockState s = etat(dx, dy, dz);
                Profil f = Profil.de(s);
                r = DIFFERENT;
                if (f.faces.length > 0 && PaintOps.vitreNous(s) == vitre) {
                    int n = SocleClient.marques(vue, p.set(x + dx, y + dy, z + dz));
                    if (vitre ? couleurVitre(s, n) == couleur : Peinture.argb(n) == couleur && Peinture.materiau(n) == materiau) r = f;
                }
                profils[i] = r;
            }
            return r == DIFFERENT ? null : (Profil) r;
        }

        /** Face qui ne se voit pas : contre un bloc plein, ou contre une forme qui la couvre (l'hologramme ne les retire pas toutes). */
        boolean cachee(Profil.Face f) {
            return f.bord != null && !visible(0, 0, 0, f.bord);
        }

        /** La face du voisin (dx, dy, dz) tournée vers d se voit-elle ? */
        private boolean visible(int dx, int dy, int dz, Direction d) {
            BlockState devant = etat(dx + d.getStepX(), dy + d.getStepY(), dz + d.getStepZ());
            return devant.isAir() || !devant.isSolidRender() && Block.shouldRenderFace(etat(dx, dy, dz), devant, d);
        }

        private boolean continue_(Profil.Face f, Profil.Sonde s) {
            if (s == null || !s.dehors()) return false;
            Profil v = pareil(s.dx(), s.dy(), s.dz());
            if (v == null) return false;
            if (v.plein) return f.bord != null && visible(s.dx(), s.dy(), s.dz(), f.bord);
            for (Profil.Face g : v.faces) {
                if (g.contient(f.n, s)) return g.bord == null || visible(s.dx(), s.dy(), s.dz(), g.bord);
            }
            return false;
        }

        int masque(Profil.Face f) {
            int m = 0, k = f.sommets.length;
            for (int i = 0; i < k * 2; i++) if (continue_(f, f.cotes[i])) m |= 1 << i;
            for (int i = 0; i < k; i++) { // un coin ne compte que si ses deux arêtes sont connectées
                if ((m >> (i * 2 + k * 2 - 1) % (k * 2) & m >> i * 2 & 1) == 0 || f.coins[i] == null) continue;
                // deux voisins coupés en biais (escalier de pentes) : leur diagonale file devant nous, pas de retour d'angle
                if (continue_(f, f.coins[i]) || !continue_(f, f.biais[i * 2]) && !continue_(f, f.biais[i * 2 + 1])) m |= 1 << Profil.COINS + i;
            }
            if (!f.carre) for (int i = 0; i < k * 2; i++) {
                if ((m >> i & 1) == 0 && continue_(f, f.suites[i * 2]) && !continue_(f, f.suites[i * 2 + 1])) m |= 1 << Profil.SUITES + i;
            }
            return m;
        }
    }

    /** Textures des 4 quarts d'une face qui couvre tout le bloc : gauche-haut, droite-haut, gauche-bas, droite-bas. */
    static String[] quarts(Profil.Face f, int masque) {
        boolean[][] cote = new boolean[2][2], haut = new boolean[2][2], coin = new boolean[2][2];
        for (int i = 0; i < 4; i++) {
            double[] a = f.sommets[i], b = f.sommets[(i + 1) % 4];
            double ua = f.projection.u(a), va = f.projection.v(a), ub = f.projection.u(b), vb = f.projection.v(b);
            coin[ua < .5 ? 0 : 1][va < .5 ? 0 : 1] = (masque >> Profil.COINS + i & 1) != 0;
            for (int j = 0; j < 2; j++) {
                double t = .25 + .5 * j, u = ua + (ub - ua) * t, v = va + (vb - va) * t;
                boolean c = (masque >> i * 2 + j & 1) != 0;
                if (Math.abs(ua - ub) < 1e-3) cote[u < .5 ? 0 : 1][v < .5 ? 0 : 1] = c;
                else haut[v < .5 ? 0 : 1][u < .5 ? 0 : 1] = c;
            }
        }
        String[] r = new String[4];
        for (int hv = 0; hv < 2; hv++) for (int hu = 0; hu < 2; hu++) {
            boolean bv = !cote[hu][hv], bh = !haut[hv][hu];
            r[hu + 2 * hv] = bv ? bh ? ANGLE : COTE : bh ? HAUT : coin[hu][hv] ? RIEN : CREUX;
        }
        return r;
    }

    /**
     * Texture qui réunit ces 4 quarts en une seule face, ou null (angle rentrant, bord sur une moitié seulement).
     * Une face de vaisseau est recalculée à chaque image par SpaceCraft : en poser une au lieu de quatre se voit sur les FPS.
     */
    static String entier(String[] t) {
        int k = 0;
        for (int i = 0; i < 4; i++) {
            if (t[i].equals(CREUX)) return null;
            boolean droite = (i & 1) != 0, bas = (i & 2) != 0;
            if (t[i].equals(COTE) || t[i].equals(ANGLE)) k |= (droite ? 2 : 1) << (bas ? 4 : 0);
            if (t[i].equals(HAUT) || t[i].equals(ANGLE)) k |= (bas ? 8 : 4) << (droite ? 4 : 0);
        }
        int bords = k & 15;
        if (bords != k >> 4) return null; // les deux moitiés d'un même côté ne sont pas pareilles
        return switch (bords) {
            case 0 -> RIEN;
            case 3 -> COTE;
            case 12 -> HAUT;
            case 15 -> ANGLE;
            default -> RIEN + bords;
        };
    }

    /** Côtés d'une texture qui portent un cadre : 1 gauche + 2 droite + 4 haut + 8 bas ; angle rentrant = tous. */
    static int cadre(String bord) {
        return switch (bord) {
            case "_c" -> 0;
            case "_cv" -> 3;
            case "_ch" -> 12;
            default -> bord.length() > 2 && Character.isDigit(bord.charAt(2)) ? Integer.parseInt(bord.substring(2)) : 15;
        };
    }

    /**
     * Coordonnée du bloc (0..1) ramenée dans sa moitié de la texture de 2 blocs, un peu en dedans du bord du bloc :
     * juste derrière un côté sans cadre se trouve le cadre du bloc suivant, que le filtrage des vaisseaux attrapait
     * (trait fin). pixel = taille d'un pixel de la texture ; cadre : bit 0 = côté bas de la coordonnée, bit 1 = côté haut.
     */
    static float moitie(float c, float signe, int parite, float pixel, int cadre) {
        int cellule = (int) Math.floor(signe * (0.5f + parite));
        float debut = Math.floorMod(cellule, 2) / 2f;
        float v = debut + (signe * (c + parite) - cellule) / 2f;
        return Math.clamp(v, debut + ((cadre & 1) != 0 ? pixel / 2 : pixel), debut + 0.5f - ((cadre & 2) != 0 ? pixel / 2 : pixel));
    }
}
