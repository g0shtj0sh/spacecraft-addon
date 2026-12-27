package fr.scaddons.utilities.client;

import com.mojang.math.*;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.client.render.multicell.MultiCellPartModel;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.multicell.FootprintBlock;
import fr.scaddons.utilities.*;
import java.util.*;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.*;
import net.minecraft.client.resources.model.*;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Modèles qui dépendent du lieu : l'aspect d'une machine, la forme d'un rail. Les géométries restent partagées par SpaceCraft (multicell_part). */
public final class Modeles {
    private Modeles() { }
    static void enregistrer() { CustomUnbakedBlockStateModel.register(Machine.ID, Machine.CODEC); CustomUnbakedBlockStateModel.register(Rail.ID, Rail.CODEC); }

    /** Un modèle à choisir selon l'endroit ; hors du monde (main, plan, fissures) : le premier, en marche. */
    public abstract static class Variable implements BlockStateModel, FabricBlockStateModel {
        abstract BlockStateModel base();
        /** ou : dans le repère du lieu ; vue et la : le même bloc dans le repère de la vue. */
        public abstract BlockStateModel choisir(Modules.Lieu lieu, BlockPos ou, BlockGetter vue, BlockPos la, BlockState s);
        private BlockStateModel ici(BlockAndTintGetter vue, BlockPos p, BlockState s) { return vue == BlockAndTintGetter.EMPTY || vue.getClass().getName().startsWith("com.spacecraft.") ? base() : choisir(Modules.monde(), p, vue, p, s); }
        @Override public void collectParts(RandomSource r, List<BlockStateModelPart> l) { base().collectParts(r, l); }
        @Override public void emitQuads(QuadEmitter e, BlockAndTintGetter vue, BlockPos p, BlockState s, RandomSource r, Predicate<Direction> cache) { ((FabricBlockStateModel) ici(vue, p, s)).emitQuads(e, vue, p, s, r, cache); }
        @Override public Object createGeometryKey(BlockAndTintGetter vue, BlockPos p, BlockState s, RandomSource r) { return ((FabricBlockStateModel) ici(vue, p, s)).createGeometryKey(vue, p, s, r); }
        @Override public Material.Baked particleMaterial() { return base().particleMaterial(); }
        @Override public int materialFlags() { return base().materialFlags(); }
    }

    private static BlockStateModel cuire(Identifier m, Quadrant x, Quadrant y, Quadrant z, BlockState s, ModelBaker b) { return new MultiCellPartModel.Unbaked(new Variant(m, new Variant.SimpleModelState(x, y, z, false))).asRoot().bake(s, b); }
    /** Racine à elle : une seule cuisson par entrée d'états, au premier niveau (exigence de multicell_part). */
    private abstract static class Racine implements CustomUnbakedBlockStateModel {
        abstract List<Identifier> modeles(); abstract BlockStateModel tout(BlockState s, ModelBaker b);
        @Override public void resolveDependencies(ResolvableModel.Resolver r) { modeles().forEach(r::markDependency); }
        @Override public BlockStateModel bake(ModelBaker b) { throw new IllegalStateException("modèle de Josh's Utilities imbriqué dans un autre"); }
        @Override public BlockStateModel.UnbakedRoot asRoot() {
            return new BlockStateModel.UnbakedRoot() {
                private BlockStateModel cuit;
                @Override public synchronized BlockStateModel bake(BlockState s, ModelBaker b) { return cuit == null ? cuit = tout(s, b) : cuit; }
                @Override public Object visualEqualityGroup(BlockState s) { return this; }
                @Override public void resolveDependencies(ResolvableModel.Resolver r) { Racine.this.resolveDependencies(r); }
            };
        }
    }

    /** Une case de machine : un modèle par aspect, dans l'ordre des numéros envoyés ; tant que le serveur n'a rien dit, le dernier (éteint). */
    static final class Machine extends Racine {
        static final Identifier ID = Utilities.id("machine");
        static final MapCodec<Machine> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Identifier.CODEC.listOf(1, 8).fieldOf("models").forGetter(m -> m.modeles), Quadrant.CODEC.optionalFieldOf("x", Quadrant.R0).forGetter(m -> m.x),
            Quadrant.CODEC.optionalFieldOf("y", Quadrant.R0).forGetter(m -> m.y), Quadrant.CODEC.optionalFieldOf("z", Quadrant.R0).forGetter(m -> m.z)).apply(i, Machine::new));
        private final List<Identifier> modeles; private final Quadrant x, y, z;
        Machine(List<Identifier> m, Quadrant x, Quadrant y, Quadrant z) { modeles = m; this.x = x; this.y = y; this.z = z; }
        @Override public MapCodec<Machine> codec() { return CODEC; }
        @Override List<Identifier> modeles() { return modeles; }
        @Override BlockStateModel tout(BlockState s, ModelBaker b) {
            BlockStateModel[] m = new BlockStateModel[modeles.size()]; for (int i = 0; i < m.length; i++) m[i] = cuire(modeles.get(i), x, y, z, s, b);
            return new Variable() {
                @Override BlockStateModel base() { return m[0]; }
                @Override public BlockStateModel choisir(Modules.Lieu l, BlockPos ou, BlockGetter vue, BlockPos la, BlockState e) {
                    int a = l.aspect(e.getBlock() instanceof FootprintBlock f ? f.mainCell(e, ou) : ou); return m[a < 0 || a >= m.length ? m.length - 1 : a];
                }
            };
        }
    }

    /** Rail : droit, montant ou angle, allumé ou coupé. Le cadre connu décide ; sans lui, les rails voisins. */
    static final class Rail extends Racine {
        static final Identifier ID = Utilities.id("rail");
        /** Droit (le long de x, ouvert vers le haut), montant (vertical, ouvert à l'ouest), angle (vers l'ouest et le haut) ; allumés puis coupés. */
        static final MapCodec<Rail> CODEC = Identifier.CODEC.listOf(6, 6).fieldOf("models").xmap(Rail::new, r -> r.modeles);
        private static final int DROIT = 0, MONTANT = 1, ANGLE = 2;
        private final List<Identifier> modeles; Rail(List<Identifier> m) { modeles = m; }
        @Override public MapCodec<Rail> codec() { return CODEC; }
        @Override List<Identifier> modeles() { return modeles; }
        @Override BlockStateModel tout(BlockState s, ModelBaker b) {
            BlockStateModel[][] m = new BlockStateModel[6][36];
            for (int k = 0; k < 6; k++) {
                Direction un = k % 3 == DROIT ? Direction.EAST : k % 3 == MONTANT ? Direction.UP : Direction.WEST, deux = k % 3 == MONTANT ? Direction.WEST : Direction.UP;
                for (Quadrant x : Quadrant.values()) for (Quadrant y : Quadrant.values()) for (Quadrant z : Quadrant.values()) {
                    OctahedralGroup g = Quadrant.fromXYZAngles(x, y, z); int c = cle(g.rotate(un), g.rotate(deux)); if (m[k][c] == null) m[k][c] = cuire(modeles.get(k), x, y, z, s, b);
                }
            }
            return new Variable() {
                @Override BlockStateModel base() { return m[DROIT][cle(Direction.EAST, Direction.UP)]; }
                @Override public BlockStateModel choisir(Modules.Lieu l, BlockPos ou, BlockGetter vue, BlockPos la, BlockState e) {
                    Modules.Cadre c = l.cadre(ou); int coupe = c != null && c.allume() ? 0 : 3; Direction[] d = c != null ? c.interieur(ou) : null;
                    if (d != null && d.length == 2) return m[ANGLE + coupe][cle(d[0], d[1])];
                    if (d != null) return droit(m, coupe, autre(c.plan(), d[0].getAxis()), d[0]);
                    Direction un = null; for (Direction v : Direction.values()) if (vue.getBlockState(la.relative(v)).getBlock() instanceof RailBlock) { if (vue.getBlockState(la.relative(v.getOpposite())).getBlock() instanceof RailBlock) { un = v; break; } if (un == null) un = v; else return m[ANGLE + coupe][cle(un, v)]; }
                    Direction face = SEBlock.facing(e); Direction.Axis long_ = un != null ? un.getAxis() : face.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
                    return droit(m, coupe, long_, face.getAxis() != long_ ? face : long_ == Direction.Axis.Y ? Direction.WEST : Direction.UP);
                }
            };
        }
        private static BlockStateModel droit(BlockStateModel[][] m, int coupe, Direction.Axis a, Direction vers) { return m[(a == Direction.Axis.Y ? MONTANT : DROIT) + coupe][cle(Direction.fromAxisAndDirection(a, Direction.AxisDirection.POSITIVE), vers)]; }
        private static Direction.Axis autre(Direction.Axis a, Direction.Axis b) { for (Direction.Axis x : Direction.Axis.values()) if (x != a && x != b) return x; throw new IllegalStateException(); }
        private static int cle(Direction a, Direction b) { return a.ordinal() * 6 + b.ordinal(); }
    }
}
