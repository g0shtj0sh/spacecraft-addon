package fr.scaddons.peinture.client;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Modèle d'origine dont toutes les faces sans teinte reçoivent l'index de teinte 0. */
final class TintedModel implements BlockStateModel {
    /** Parties déjà converties (partagées par tous les états qui utilisent la même partie). */
    private static final Map<BlockStateModelPart, BlockStateModelPart> CACHE = new ConcurrentHashMap<>();

    private final BlockStateModel wrapped;

    TintedModel(BlockStateModel wrapped) {
        this.wrapped = wrapped;
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        List<BlockStateModelPart> tmp = new ArrayList<>(2);
        wrapped.collectParts(random, tmp);
        for (BlockStateModelPart p : tmp) {
            parts.add(CACHE.computeIfAbsent(p, TintedPart::new));
        }
    }

    @Override
    public Material.Baked particleMaterial() {
        return wrapped.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return wrapped.materialFlags();
    }
}
