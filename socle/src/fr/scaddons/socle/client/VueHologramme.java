package fr.scaddons.socle.client;

import fr.scaddons.socle.Canal;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/**
 * L'hologramme vu comme un petit monde, le temps d'un maillage (un seul fil) : les cases du plan encore affichées et leurs
 * marques. Seules les cases du même statut se voient entre elles (à poser, flottant...), comme les faces que SpaceCraft
 * cache. Les blocs déjà posés n'y sont pas.
 */
public final class VueHologramme implements BlockAndTintGetter {
    /** Statut « conflit » de SpaceCraft : la case reste rouge, sans matériau. */
    private static final int CONFLIT = 3;

    private final Long2ObjectOpenHashMap<CaseHologramme> cases;
    private final Long2IntOpenHashMap marques;
    private int statut;
    private boolean choisi;

    VueHologramme(List<?> cells, Long2IntOpenHashMap marques) {
        this.marques = marques;
        cases = new Long2ObjectOpenHashMap<>(cells.size());
        for (Object o : cells) if (o instanceof CaseHologramme c) cases.put(c.sca$pos().asLong(), c);
    }

    /** Modèle d'une case selon ses marques (matériau, textures connectées) ; le violet reste une simple teinte. */
    BlockStateModel modele(BlockPos pos, BlockStateModel origine) {
        choisi = false;
        CaseHologramme c = cases.get(pos.asLong());
        if (c == null) return origine;
        statut = c.sca$statut();
        if (statut == CONFLIT || !(origine instanceof ChoixModele)) return origine;
        BlockStateModel m = ChoixModele.resoudre(origine, Canal.CREATIF.ecrire(marque(pos), 0), this, pos, pos, c.sca$etat());
        choisi = m != origine;
        return m;
    }

    /** La case en cours a un modèle sorti d'une enveloppe d'addon (vrai aussi pour un bloc ni peint ni créatif). */
    boolean choisi() {
        return choisi;
    }

    int marque(BlockPos pos) {
        return marques.get(pos.asLong());
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        CaseHologramme c = cases.get(pos.asLong());
        return c == null || c.sca$statut() != statut ? Blocks.AIR.defaultBlockState() : c.sca$etat();
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public CardinalLighting cardinalLighting() {
        return CardinalLighting.DEFAULT;
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return -1;
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return LevelLightEngine.EMPTY;
    }

    @Override
    public int getHeight() {
        return 4096;
    }

    @Override
    public int getMinY() {
        return -2048;
    }
}
