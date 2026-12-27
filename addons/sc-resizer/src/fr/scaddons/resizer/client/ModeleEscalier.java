package fr.scaddons.resizer.client;

import com.spacecraft.grid.construction.BuildStage;
import fr.scaddons.resizer.EscalierBlock;
import fr.scaddons.resizer.Motif;
import fr.scaddons.resizer.ResizerMod;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Une case d'escalier de bord : pose les marches et les limons d'un {@link StyleEscalier} sur les cotes de {@link Motif}. Tout est dessiné dans le repère du motif (haut au nord), coupé par la case, puis tourné.
 */
final class ModeleEscalier extends ModeleCase {
    /** Le limon peut dépasser d'autant au-dessus de sa case quand rien ne le continue : rogné au ras, il ferait une encoche au passage d'une case à l'autre. */
    static final double DEPASSE = .11;
    /** Style dessiné ; un choix entre plusieurs viendra avec le deuxième. */
    private static final StyleEscalier STYLE = new StyleBord();
    private static final int GAUCHE = 1, DROITE = 2, DESSUS = 4, DESSOUS = 8, DEVANT = 16, DERRIERE = 32;

    private final Motif motif;
    private final Direction monte;
    private final BakedQuad.MaterialInfo matiere, lampe;
    private final Material.Baked particule;
    private final AtomicReferenceArray<Piece3D> selonVoisines = new AtomicReferenceArray<>(64);

    ModeleEscalier(BlockState s, ModelBaker b) {
        motif = EscalierBlock.motif(s);
        monte = s.getValue(EscalierBlock.MONTE);
        BuildStage p = BuildStage.of(s);
        var image = p == BuildStage.FRAME ? Images.sc("block/construction_frame") : ResizerMod.id("block/" + STYLE.image() + (p == BuildStage.COMPLETE ? "" : "_worn"));
        matiere = b.compute(new Images.CleSimple(image));
        lampe = p == BuildStage.COMPLETE ? Images.info(b, ResizerMod.id("block/" + STYLE.image()), -1, 15) : matiere;
        particule = b.compute(new Images.CleParticule(Images.sc("block/light_armor_block")));
    }

    /** Rectangle de l'image du style (64 × 64), en part d'image : u0, v0, u1, v1. */
    static double[] zone(double u0, double v0, double u1, double v1) {
        // Un quart de pixel de marge : l'image voisine ne bave pas.
        return new double[] {(u0 + .25) / 64, (v0 + .25) / 64, (u1 - .25) / 64, (v1 - .25) / 64};
    }

    @Override
    Material.Baked particule() {
        return particule;
    }

    @Override
    int drapeaux() {
        return matiere.flags() | lampe.flags();
    }

    @Override
    BlockStateModelPart seule() {
        return piece(0);
    }

    @Override
    BlockStateModelPart parmi(BlockAndTintGetter vue, BlockPos p, BlockState s) {
        Direction droite = monte.getClockWise();
        int v = suite(vue, p.relative(droite.getOpposite()), 0) ? GAUCHE : 0;
        if (suite(vue, p.relative(droite), 0)) v |= DROITE;
        if (suite(vue, p.above(), -motif.l)) v |= DESSUS;
        if (suite(vue, p.below(), motif.l)) v |= DESSOUS;
        if (suite(vue, p.relative(monte), motif.h)) v |= DERRIERE;
        if (suite(vue, p.relative(monte.getOpposite()), -motif.h)) v |= DEVANT;
        return piece(v);
    }

    /** La case voisine porte-t-elle la suite du même escalier ? ecart : ce que change son plan. */
    private boolean suite(BlockAndTintGetter vue, BlockPos p, int ecart) {
        BlockState s = vue.getBlockState(p);
        if (!(s.getBlock() instanceof EscalierBlock) || s.getValue(EscalierBlock.MONTE) != monte) return false;
        Motif m = EscalierBlock.motif(s);
        return m.l == motif.l && m.h == motif.h && m.d == motif.d + ecart;
    }

    private Piece3D piece(int voisines) {
        Piece3D p = selonVoisines.get(voisines);
        if (p == null) selonVoisines.set(voisines, p = new Dessin(voisines).fait());
        return p;
    }

    /** Une case en cours de dessin ; les styles s'en servent pour poser leurs morceaux, coupés et raccordés ici. */
    final class Dessin {
        final int voisines;
        final List<BakedQuad>[] faces = Piece3D.vide();

        Dessin(int voisines) {
            this.voisines = voisines;
        }

        Piece3D fait() {
            for (int i = (int) Math.round(3 / Motif.HAUT); i * Motif.HAUT > -1; i--) {
                double y = i * Motif.HAUT, z0 = (motif.d - motif.l * y) / motif.h, z1 = z0 + motif.pas;
                // Une marche déborde un peu derrière elle, sous la suivante.
                if (z0 < 1 + Motif.HAUT && z1 > 0) STYLE.marche(this, y, z0, z1);
            }
            STYLE.dessous(this);
            // Bas de l'escalier : la ligne des marches touche le coin avant de la case, et rien ne continue ni devant ni dessous.
            boolean pied = motif.d == motif.h && (voisines & (DEVANT | DESSOUS)) == 0;
            for (int cote = 0; cote < 2; cote++) if (libre(cote)) STYLE.limon(this, cote, pied);
            return new Piece3D(faces, particule, drapeaux());
        }

        /** Bord sans escalier à côté : 0 à gauche, 1 à droite. */
        boolean libre(int cote) {
            return (voisines & (cote == 0 ? GAUCHE : DROITE)) == 0;
        }

        /** Bande le long de la pente, de x0 à x1, entre deux hauteurs au-dessus de la ligne des marches. */
        void bande(double x0, double x1, double bas, double haut, double[] zone) {
            List<double[]> p = new ArrayList<>();
            for (double[] c : new double[][] {{0, bas}, {1, bas}, {1, haut}, {0, haut}}) p.add(new double[] {c[0], (motif.d - motif.h * c[0]) / (double) motif.l + c[1]});
            prisme(p, x0, x1, (voisines & DESSUS) != 0 ? 1 : 1 + DEPASSE, zone, matiere, q -> {
                double v = (q[1] - (motif.d - motif.h * q[0]) / (double) motif.l - bas) / (haut - bas);
                return new double[] {q[0], 1 - v};
            });
        }

        /** Pavé droit. L'image suit la case dans la longueur : elle ne s'étire pas sur une marche profonde. */
        void pave(double x0, double x1, double y0, double y1, double z0, double z1, double[] zone, boolean eclaire) {
            if (x1 - x0 < 1e-6 || y1 - y0 < 1e-6 || z1 - z0 < 1e-6) return;
            List<double[]> p = new ArrayList<>(List.of(new double[] {z0, y0}, new double[] {z1, y0}, new double[] {z1, y1}, new double[] {z0, y1}));
            boolean couche = z1 - z0 > y1 - y0;
            prisme(p, x0, x1, 1, zone, eclaire ? lampe : matiere, q -> new double[] {q[0], couche ? q[0] : 1 - (q[1] - y0) / (y1 - y0)});
        }

        /** Extrude un profil (z, y) entre deux x, coupé par la case, en haut à plafond. image : place dans la zone, d'après le profil. */
        void prisme(List<double[]> profil, double x0, double x1, double plafond, double[] zone, BakedQuad.MaterialInfo m, java.util.function.Function<double[], double[]> image) {
            double z0 = 9, z1 = -9, y0 = 9, y1 = -9;
            for (double[] a : profil) {
                z0 = Math.min(z0, a[0]);
                z1 = Math.max(z1, a[0]);
                y0 = Math.min(y0, a[1]);
                y1 = Math.max(y1, a[1]);
            }
            // Côtés où le morceau continue vraiment dans la case voisine ; s'il s'arrête pile au bord, sa face reste à dessiner.
            int coupes = voisines & ((z0 < -1e-6 ? DERRIERE : 0) | (z1 > 1 + 1e-6 ? DEVANT : 0) | (y0 < -1e-6 ? DESSOUS : 0) | (y1 > 1 + 1e-6 ? DESSUS : 0));
            for (double[] k : new double[][] {{-1, 0, 0}, {1, 0, 1}, {0, -1, 0}, {0, 1, plafond}}) profil = couper(profil, k);
            if (profil.size() < 3) return;
            int n = profil.size();
            // Les deux joues, sauf celle que la case voisine continue.
            double[][] uv = new double[n][], g = new double[n][], d = new double[n][], uvi = new double[n][];
            for (int i = 0; i < n; i++) {
                double[] a = profil.get(i), t = image.apply(a);
                d[i] = new double[] {x1, a[1], a[0]};
                uv[i] = place(zone, t[0], t[1]);
                double[] b = profil.get(n - 1 - i), u = image.apply(b);
                g[i] = new double[] {x0, b[1], b[0]};
                uvi[i] = place(zone, u[0], u[1]);
            }
            // Profil donné dans le sens (z, y) direct : vu du côté x positif, il tourne dans le sens des aiguilles.
            if (x1 < 1 - 1e-6 || (voisines & DROITE) == 0) polygone(inverse(d), inverse(uv), Direction.EAST, m);
            if (x0 > 1e-6 || (voisines & GAUCHE) == 0) polygone(inverse(g), inverse(uvi), Direction.WEST, m);
            for (int i = 0; i < n; i++) {
                double[] a = profil.get(i), b = profil.get((i + 1) % n);
                double nz = b[1] - a[1], ny = a[0] - b[0], t = Math.hypot(nz, ny);
                if (t < 1e-6) continue;
                Direction sens = Math.abs(ny) >= Math.abs(nz) ? ny > 0 ? Direction.UP : Direction.DOWN : nz > 0 ? Direction.SOUTH : Direction.NORTH;
                if (coupe(a, b, coupes)) continue;
                double[] ta = image.apply(a), tb = image.apply(b);
                boolean plat = Math.abs(ta[1] - tb[1]) < 1e-6;
                double[][] q = {{x0, a[1], a[0]}, {x1, a[1], a[0]}, {x1, b[1], b[0]}, {x0, b[1], b[0]}};
                double large = Math.min(1, x1 - x0);
                double[][] w = plat ? new double[][] {place(zone, ta[0], 0), place(zone, ta[0], 1), place(zone, tb[0], 1), place(zone, tb[0], 0)}
                    : new double[][] {place(zone, 0, ta[1]), place(zone, large, ta[1]), place(zone, large, tb[1]), place(zone, 0, tb[1])};
                polygone(q, w, sens, m);
            }
        }

        /** Tranche nette au bord de la case, que la case d'à côté continue : rien à dessiner. */
        boolean coupe(double[] a, double[] b, int voisines) {
            return a[0] < 1e-6 && b[0] < 1e-6 && (voisines & DERRIERE) != 0 || a[0] > 1 - 1e-6 && b[0] > 1 - 1e-6 && (voisines & DEVANT) != 0
                || a[1] < 1e-6 && b[1] < 1e-6 && (voisines & DESSOUS) != 0 || a[1] > 1 - 1e-6 && b[1] > 1 - 1e-6 && (voisines & DESSUS) != 0;
        }

        void polygone(double[][] p, double[][] uv, Direction sens, BakedQuad.MaterialInfo m) {
            for (int i = 1; i + 1 < p.length; i += 2) {
                int c = Math.min(i + 2, p.length - 1);
                double[][] q = {tourne(p[0]), tourne(p[i]), tourne(p[i + 1]), tourne(p[c])};
                faces[6].add(Quads.quad(q, new double[][] {uv[0], uv[i], uv[i + 1], uv[c]}, tourne(sens), m));
            }
        }

        double[] tourne(double[] p) {
            return switch (monte) {
                case SOUTH -> new double[] {1 - p[0], p[1], 1 - p[2]};
                case WEST -> new double[] {p[2], p[1], 1 - p[0]};
                case EAST -> new double[] {1 - p[2], p[1], p[0]};
                default -> p;
            };
        }

        Direction tourne(Direction d) {
            if (d.getAxis() == Direction.Axis.Y) return d;
            for (Direction v = Direction.NORTH; v != monte; v = v.getClockWise()) d = d.getClockWise();
            return d;
        }
    }

    private static double[][] inverse(double[][] p) {
        double[][] r = new double[p.length][];
        for (int i = 0; i < r.length; i++) r[i] = p[r.length - 1 - i];
        return r;
    }

    private static double[] place(double[] zone, double u, double v) {
        return new double[] {zone[0] + Math.clamp(u, 0, 1) * (zone[2] - zone[0]), zone[1] + Math.clamp(v, 0, 1) * (zone[3] - zone[1])};
    }

    private static List<double[]> couper(List<double[]> p, double[] k) {
        List<double[]> r = new ArrayList<>();
        for (int i = 0; i < p.size(); i++) {
            double[] a = p.get(i), b = p.get((i + 1) % p.size());
            double ca = a[0] * k[0] + a[1] * k[1] - k[2], cb = b[0] * k[0] + b[1] * k[1] - k[2];
            if (ca <= 1e-9) r.add(a);
            if (ca < -1e-9 && cb > 1e-9 || ca > 1e-9 && cb < -1e-9) {
                double t = ca / (ca - cb);
                r.add(new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
            }
        }
        // Points confondus après la coupe.
        for (int i = r.size() - 1; i >= 0 && r.size() > 1; i--) {
            double[] a = r.get(i), b = r.get((i + 1) % r.size());
            if (Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) < 1e-7) r.remove(i);
        }
        return r;
    }
}
