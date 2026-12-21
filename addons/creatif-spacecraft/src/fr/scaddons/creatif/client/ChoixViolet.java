package fr.scaddons.creatif.client;

import fr.scaddons.socle.Canal;
import fr.scaddons.socle.client.ChoixModele;
import fr.scaddons.socle.client.SocleClient;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Modèle des blocs qui ont une version créative : à chaque position, le rendu demande au socle la marque CREATIF
 * et prend le modèle violet ou le modèle d'origine. Au sol : emitQuads (Fabric Renderer API, Sodium compris) ;
 * sur un vaisseau : le socle appelle choisir() au moment de construire le maillage. Sans position (objet en main,
 * particules) : modèle d'origine.
 */
public final class ChoixViolet implements BlockStateModel, FabricBlockStateModel, ChoixModele {
    private final BlockStateModel normal;
    private final BlockStateModel violet;

    public ChoixViolet(BlockStateModel normal) {
        this.normal = normal;
        this.violet = new VioletModel(normal);
    }

    @Override
    public BlockStateModel choisir(int marques) {
        return Canal.CREATIF.lire(marques) != 0 ? violet : normal;
    }

    private BlockStateModel choisir(BlockAndTintGetter getter, BlockPos pos) {
        return choisir(SocleClient.marques(getter, pos));
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter getter, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cullTest) {
        ((FabricBlockStateModel) (Object) choisir(getter, pos)).emitQuads(emitter, getter, pos, state, random, cullTest);
    }

    @Override
    public Object createGeometryKey(BlockAndTintGetter getter, BlockPos pos, BlockState state, RandomSource random) {
        return null; // dépend de la position : jamais mis en cache
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        normal.collectParts(random, parts);
    }

    @Override
    public Material.Baked particleMaterial() {
        return normal.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return normal.materialFlags();
    }
}
