package fr.scaddons.resizer.client;

import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModelPart;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Modèle d'une de nos cases : dessiné à la demande, selon les voisines quand on les connaît (monde, vaisseau). */
abstract class ModeleCase implements BlockStateModel, FabricBlockStateModel {
    private BlockStateModelPart seule;

    /** La case parmi ses voisines ; null si rien n'est visible. */
    abstract BlockStateModelPart parmi(BlockAndTintGetter vue, BlockPos p, BlockState s);

    /** La case sans voisine connue : aperçu, hologramme, fissures. */
    abstract BlockStateModelPart seule();

    @Override
    public void collectParts(RandomSource r, List<BlockStateModelPart> sortie) {
        if (seule == null) seule = seule();
        sortie.add(seule);
    }

    @Override
    public void emitQuads(QuadEmitter e, BlockAndTintGetter vue, BlockPos p, BlockState s, RandomSource r, Predicate<Direction> cache) {
        BlockStateModelPart part;
        if (vue == BlockAndTintGetter.EMPTY) {
            if (seule == null) seule = seule();
            part = seule;
        } else part = parmi(vue, p, s);
        if (part != null) ((FabricBlockStateModelPart) part).emitQuads(e, cache);
    }

    abstract Material.Baked particule();

    abstract int drapeaux();

    @Override
    public Material.Baked particleMaterial() {
        return particule();
    }

    @BakedQuad.MaterialFlags
    @Override
    public int materialFlags() {
        return drapeaux();
    }
}
