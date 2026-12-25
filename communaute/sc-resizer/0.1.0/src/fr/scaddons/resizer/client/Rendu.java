package fr.scaddons.resizer.client;

import com.spacecraft.grid.construction.BuildStage;
import fr.scaddons.resizer.ResizerMod;
import fr.scaddons.resizer.Tranche;
import fr.scaddons.resizer.TrancheBlock;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Porte d'entrée du dessin : modèles sans fichier (un par état, calculé quand on le voit), et questions posées par nos mixins. */
public final class Rendu {
    private static final Map<Tranche, float[]> CONTOURS = new ConcurrentHashMap<>();

    private Rendu() {}

    static void declarer() {
        ModelLoadingPlugin.register(c -> {
            for (Block b : ResizerMod.tranches()) c.registerBlockStateResolver(b, r -> tous(r.block(), r::setModel, ModeleTranche::new));
            c.registerBlockStateResolver(ResizerMod.ESCALIER, r -> tous(r.block(), r::setModel, ModeleEscalier::new));
        });
    }

    private static void tous(Block b, java.util.function.BiConsumer<BlockState, BlockStateModel.UnbakedRoot> poser, BiFunction<BlockState, ModelBaker, BlockStateModel> modele) {
        BlockStateModel.UnbakedRoot racine = new BlockStateModel.UnbakedRoot() {
            @Override
            public BlockStateModel bake(BlockState s, ModelBaker four) {
                return modele.apply(s, four);
            }

            @Override
            public Object visualEqualityGroup(BlockState s) {
                return s;
            }

            @Override
            public void resolveDependencies(ResolvableModel.Resolver r) {}
        };
        for (BlockState s : b.getStateDefinition().getPossibleStates()) poser.accept(s, racine);
    }

    public static boolean estNotre(BlockStateModel m) {
        return m instanceof ModeleCase;
    }

    public static BlockStateModelPart parmi(BlockStateModel m, BlockAndTintGetter vue, BlockPos p, BlockState s) {
        return ((ModeleCase) m).parmi(vue, p, s);
    }

    public static BlockState pareille(BlockState s) {
        return s.getBlock() instanceof TrancheBlock b && BuildStage.isOperational(s) ? Geometrie.pareille(b, TrancheBlock.tranche(s)) : s;
    }

    /** Arêtes exactes d'une tranche, six nombres par arête ; null pour les autres blocs. */
    public static float[] contour(BlockState s) {
        Tranche t = ResizerMod.de(s);
        return t == null ? null : CONTOURS.computeIfAbsent(t, x -> {
            Set<java.util.List<Float>> r = new HashSet<>();
            for (Geometrie.Face f : Geometrie.de(t).faces) {
                double[][] v = f.face.vertices();
                for (int i = 0; i < v.length; i++) {
                    double[] a = v[i], b = v[(i + 1) % v.length];
                    boolean avant = a[0] != b[0] ? a[0] < b[0] : a[1] != b[1] ? a[1] < b[1] : a[2] < b[2];
                    double[] p = avant ? a : b, q = avant ? b : a;
                    r.add(java.util.List.of((float) p[0], (float) p[1], (float) p[2], (float) q[0], (float) q[1], (float) q[2]));
                }
            }
            float[] sortie = new float[r.size() * 6];
            int i = 0;
            for (var l : r) for (float n : l) sortie[i++] = n;
            return sortie;
        });
    }
}
