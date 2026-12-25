package fr.scaddons.robotprinter.client;

import com.spacecraft.client.projection.ClientProjections;
import com.spacecraft.network.payload.ProjectionPayload;
import com.spacecraft.ship.ShipEntity;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Le vaisseau en chantier vu par ses robots : ils restent dehors (ni dans l'hologramme, ni dans la cabine) et en font le tour pour se déplacer. Positions du monde. */
final class Contour {
    private static final int LOIN = 12, VOLUME_MAX = 1_500_000, PAS_MAX = 12_000;
    private static final Direction[] COTES = Direction.values();

    final Object plan, transform;
    private final Level monde;
    private final BoundingBox b;           // le plan, plus une case d'air tout autour
    private final int lx, ly, lz;
    /** Cases du plan et vides enfermés dedans. */
    private final BitSet dedans;
    /** Cases tenues par un vrai vaisseau : ses blocs ne sont pas dans le monde. */
    private final @Nullable BitSet coque;
    private final int blocs;

    private Contour(Level monde, ClientProjections.Projection p) {
        this.monde = monde;
        plan = p.plan();
        transform = p.transform();
        b = p.transform().toGrid(p.plan().bounds()).inflatedBy(1);
        lx = b.getXSpan();
        ly = b.getYSpan();
        lz = b.getZSpan();
        coque = null;
        blocs = 0;
        BitSet prevu = new BitSet();
        p.plan().forEachBlock((x, y, z, s) -> { BlockPos c = p.transform().toGrid(x, y, z); prevu.set(rang(c.getX(), c.getY(), c.getZ())); });
        dedans = enferme(prevu);
    }

    /** Autour d'un vaisseau déjà là : réparation, recyclage. */
    private Contour(Level monde, ShipEntity ship, Vec3 pose, List<BlockPos> cases) {
        this.monde = monde;
        plan = ship;
        transform = pose;
        blocs = ship.getStorage().blockCount();
        b = BoundingBox.encapsulatingPositions(cases).orElseThrow().inflatedBy(1);
        lx = b.getXSpan();
        ly = b.getYSpan();
        lz = b.getZSpan();
        coque = new BitSet();
        for (BlockPos c : cases) coque.set(rang(c.getX(), c.getY(), c.getZ()));
        dedans = (long) lx * ly * lz > VOLUME_MAX ? (BitSet) coque.clone() : enferme(boucher(coque));
    }

    /** Une coque trouée reste une coque : un vide entouré d'au moins cinq côtés sur six est dans le vaisseau. */
    private BitSet boucher(BitSet pleins) {
        byte[] cotes = new byte[lx * ly * lz];
        int[] n = {lx, ly, lz}, pas = {1, lx * lz, lx};
        for (int axe = 0; axe < 3; axe++) {
            int u = (axe + 1) % 3, v = (axe + 2) % 3;
            for (int i = 0; i < n[u]; i++) for (int j = 0; j < n[v]; j++) for (int sens = 0; sens < 2; sens++) {
                boolean vu = false;
                for (int k = 0; k < n[axe]; k++) {
                    int c = i * pas[u] + j * pas[v] + (sens == 0 ? k : n[axe] - 1 - k) * pas[axe];
                    if (pleins.get(c)) vu = true;
                    else if (vu) cotes[c]++;
                }
            }
        }
        BitSet l = (BitSet) pleins.clone();
        for (int c = 0; c < cotes.length; c++) if (cotes[c] >= 5) l.set(c);
        return l;
    }

    private BitSet enferme(BitSet prevu) {
        // ce que l'air du dessus n'atteint pas, sol et décor compris, est dedans
        BitSet dehors = new BitSet();
        ArrayDeque<int[]> file = new ArrayDeque<>();
        for (int x = b.minX(); x <= b.maxX(); x++) for (int z = b.minZ(); z <= b.maxZ(); z++) {
            if (!vide(x, b.maxY(), z)) continue;
            dehors.set(rang(x, b.maxY(), z));
            file.add(new int[] {x, b.maxY(), z});
        }
        while (!file.isEmpty()) {
            int[] c = file.poll();
            for (Direction d : COTES) {
                int x = c[0] + d.getStepX(), y = c[1] + d.getStepY(), z = c[2] + d.getStepZ();
                if (!dansBoite(x, y, z)) continue;
                int r = rang(x, y, z);
                if (dehors.get(r) || prevu.get(r) || !vide(x, y, z)) continue;
                dehors.set(r);
                file.add(new int[] {x, y, z});
            }
        }
        BitSet l = new BitSet();
        l.set(0, lx * ly * lz);
        l.andNot(dehors);
        return l;
    }

    /** Refait seulement si le vaisseau a bougé ou beaucoup changé : sinon les robots perdraient leur place à chaque bloc. */
    static @Nullable Contour autour(Level monde, int vaisseau, @Nullable Contour avant) {
        if (!(monde.getEntity(vaisseau) instanceof ShipEntity ship) || ship.getStorage().isEmpty()) return null;
        Vec3 pose = ship.getTransform().toWorld(Vec3.ZERO);
        int n = ship.getStorage().blockCount();
        if (avant != null && avant.monde == monde && avant.plan == ship && pose.distanceToSqr((Vec3) avant.transform) < 0.25 && Math.abs(n - avant.blocs) <= Math.max(8, avant.blocs / 10)) return avant;
        LongOpenHashSet cases = new LongOpenHashSet();
        ship.getStorage().forEachBlock((x, y, z, s) -> {      // un vaisseau penché déborde sur les cases voisines
            for (int k = 0; k < 8; k++) cases.add(BlockPos.containing(ship.getTransform().toWorld(new Vec3(x + ((k & 1) == 0 ? 0.1 : 0.9), y + ((k & 2) == 0 ? 0.1 : 0.9), z + ((k & 4) == 0 ? 0.1 : 0.9)))).asLong());
        });
        return new Contour(monde, ship, pose, cases.longStream().mapToObj(BlockPos::of).toList());
    }

    /** Le contour du plan montré pour cette station ; null sans hologramme (à bord, trop loin, plan pas encore reçu). */
    static @Nullable Contour de(Level monde, BlockPos station, @Nullable Contour avant) {
        ClientProjections.Projection p = ClientProjections.byKey(ProjectionPayload.WORLD, station);
        if (p == null || p.plan() == null) return null;
        if (avant != null && avant.monde == monde && avant.plan == p.plan() && avant.transform.equals(p.transform())) return avant;
        BoundingBox g = p.plan().bounds();
        if ((g.getXSpan() + 2L) * (g.getYSpan() + 2L) * (g.getZSpan() + 2L) > VOLUME_MAX) return null;
        return new Contour(monde, p);
    }

    private boolean dansBoite(int x, int y, int z) {
        return x >= b.minX() && x <= b.maxX() && y >= b.minY() && y <= b.maxY() && z >= b.minZ() && z <= b.maxZ();
    }

    private int rang(int x, int y, int z) {
        return ((y - b.minY()) * lz + z - b.minZ()) * lx + x - b.minX();
    }

    boolean interdit(int x, int y, int z) {
        return dansBoite(x, y, z) && dedans.get(rang(x, y, z));
    }

    private boolean vide(int x, int y, int z) {
        if (coque != null && dansBoite(x, y, z) && coque.get(rang(x, y, z))) return false;
        BlockPos p = new BlockPos(x, y, z);
        BlockState s = monde.getBlockState(p);
        return s.isAir() || s.getCollisionShape(monde, p).isEmpty();
    }

    private boolean libre(int x, int y, int z) {
        return !interdit(x, y, z) && vide(x, y, z);
    }

    private static Vec3 pieds(int x, int y, int z) {
        return new Vec3(x + 0.5, y + 0.1, z + 0.5);
    }

    /** Où se tenir pour souder ce bloc : dehors, au plus près, en le voyant, sans se coller à la coque ni aux autres robots. */
    Vec3 poste(BlockPos bloc, Vec3 robot, List<Vec3> autres) {
        int bx = bloc.getX(), by = bloc.getY(), bz = bloc.getZ();
        Vec3 mieux = null;
        double note = Double.MAX_VALUE;
        for (int r = 1; r <= LOIN && note > r; r++) for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) != r) continue;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d < 1.4 || d >= note) continue;
            int x = bx + dx, y = by + dy, z = bz + dz;
            if (!libre(x, y, z)) continue;
            Vec3 q = pieds(x, y, z);
            double n = d + 0.2 * Math.min(20, q.distanceTo(robot)) + (dy < 0 ? 1.5 : 0);
            boolean pris = false;
            for (Vec3 a : autres) {
                double e = a.distanceToSqr(q);
                if (e < 1.9) pris = true;
                if (e < 4.5) n += 2;
            }
            if (pris || n >= note) continue;
            for (Direction c : COTES) if (!libre(x + c.getStepX(), y + c.getStepY(), z + c.getStepZ())) n += 0.35;
            if (n < note && cache(q.add(0, 0.4, 0), Vec3.atCenterOf(bloc), bloc)) n += 4;
            if (n < note) { note = n; mieux = q; }
        }
        return mieux != null ? mieux : pieds(bx, b.maxY() + 1, bz);
    }

    /** Un bloc déjà construit entre le robot et celui qu'il soude ? */
    private boolean cache(Vec3 de, Vec3 a, BlockPos but) {
        int n = (int) Math.ceil(de.distanceTo(a) * 3);
        for (int i = 1; i < n; i++) {
            BlockPos p = BlockPos.containing(de.lerp(a, (double) i / n));
            if (!p.equals(but) && !vide(p.getX(), p.getY(), p.getZ())) return true;
        }
        return false;
    }

    /** Robots au travail sur la route. */
    private List<Vec3> genent = List.of();

    private boolean occupe(double x, double y, double z) {
        for (Vec3 o : genent) if (o.distanceToSqr(x, y, z) < 1.45) return true;
        return false;
    }

    /** Un robot peut-il être là sans mordre sur la coque, l'hologramme ou le décor ? */
    boolean tient(Vec3 p) {
        for (int k = 0; k < 8; k++) if (!libre(coin(p, k))) return false;
        return true;
    }

    private boolean libre(BlockPos c) {
        return libre(c.getX(), c.getY(), c.getZ());
    }

    private static BlockPos coin(Vec3 p, int k) {
        return BlockPos.containing(p.x + ((k & 1) == 0 ? -0.4 : 0.4), p.y + ((k & 2) == 0 ? 0 : 0.8), p.z + ((k & 4) == 0 ? -0.4 : 0.4));
    }

    /** Le trajet, sans son départ. Le départ et l'arrivée sont toujours permis (les socles touchent la station). */
    List<Vec3> chemin(Vec3 de, Vec3 a, List<Vec3> autres) {
        genent = autres.stream().filter(o -> o.distanceToSqr(de) > 1.9 && o.distanceToSqr(a) > 1.9).toList();
        BlockPos dep = BlockPos.containing(de), arr = BlockPos.containing(a);
        if (dep.equals(arr) || droit(de, a, dep, arr)) return List.of(a);
        List<Vec3> points = detour(dep, arr);
        if (points == null && !genent.isEmpty()) {      // un robot bouche le passage : il s'écartera, ou on attendra
            genent = List.of();
            points = detour(dep, arr);
        }
        if (points == null) {      // trop long à chercher : par-dessus
            double haut = Math.max(b.maxY() + 1.1, Math.max(de.y, a.y));
            return List.of(new Vec3(de.x, haut, de.z), new Vec3(a.x, haut, a.z), a);
        }
        points.set(points.size() - 1, a);
        List<Vec3> court = new ArrayList<>();
        Vec3 ici = de;
        for (int i = 0; i < points.size(); ) {
            int j = points.size() - 1;
            while (j > i && !droit(ici, points.get(j), dep, arr)) j--;
            court.add(ici = points.get(j));
            i = j + 1;
        }
        return court;
    }

    /** Le robot, un peu moins large qu'une case, passe-t-il tout droit ? */
    private boolean droit(Vec3 de, Vec3 a, BlockPos dep, BlockPos arr) {
        int n = Math.max(1, (int) Math.ceil(de.distanceTo(a) * 3));
        for (int i = 0; i <= n; i++) {
            Vec3 p = de.lerp(a, (double) i / n);
            for (int k = 0; k < 8; k++) {
                BlockPos c = coin(p, k);
                if (c.equals(dep) || c.equals(arr)) continue;
                if (!libre(c)) return false;
            }
            if (occupe(p.x, p.y, p.z)) return false;
        }
        return true;
    }

    private record Noeud(long case_, double total) {}

    private @Nullable List<Vec3> detour(BlockPos dep, BlockPos arr) {
        long but = arr.asLong();
        PriorityQueue<Noeud> file = new PriorityQueue<>((p, q) -> Double.compare(p.total, q.total));
        Long2DoubleOpenHashMap prix = new Long2DoubleOpenHashMap();
        prix.defaultReturnValue(Double.MAX_VALUE);
        Long2LongOpenHashMap venu = new Long2LongOpenHashMap();
        prix.put(dep.asLong(), 0);
        file.add(new Noeud(dep.asLong(), 0));
        for (int faits = 0; faits < PAS_MAX && !file.isEmpty(); faits++) {
            long c = file.poll().case_;
            if (c == but) {
                List<Vec3> l = new ArrayList<>();
                for (long k = but; k != dep.asLong(); k = venu.get(k)) l.add(pieds(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)));
                return l.reversed();
            }
            double p = prix.get(c) + 1;
            for (Direction d : COTES) {
                long v = BlockPos.offset(c, d);
                int x = BlockPos.getX(v), y = BlockPos.getY(v), z = BlockPos.getZ(v);
                if (p >= prix.get(v) || v != but && (!libre(x, y, z) || occupe(x + 0.5, y + 0.1, z + 0.5))) continue;
                prix.put(v, p);
                venu.put(v, c);
                file.add(new Noeud(v, p + 1.4 * (Math.abs(x - arr.getX()) + Math.abs(y - arr.getY()) + Math.abs(z - arr.getZ()))));
            }
        }
        return null;
    }
}
