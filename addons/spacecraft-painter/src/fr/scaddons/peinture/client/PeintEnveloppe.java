package fr.scaddons.peinture.client;

import fr.scaddons.socle.client.ChoixModele;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Un autre mod a emballé notre modèle : Continuity emballe TOUS les blocs dès qu'un pack de ressources a une règle de textures connectées.
 * Au sol, rien ne change (le modèle de l'autre mod dessine, le nôtre dedans). Sur un vaisseau et en hologramme, le Core
 * retrouve ici notre modèle, que l'emballage lui cachait.
 */
final class PeintEnveloppe extends WrapperBlockStateModel implements ChoixModele {
    private final PeintModel peint;

    PeintEnveloppe(BlockStateModel dehors, PeintModel peint) {
        super(dehors);
        this.peint = peint;
    }

    @Override
    public BlockStateModel choisir(int marques) {
        return peint.choisir(marques);
    }

    @Override
    public BlockStateModel choisir(int marques, BlockPos pos) {
        return peint.choisir(marques, pos);
    }

    @Override
    public BlockStateModel choisir(int marques, BlockAndTintGetter vue, BlockPos posVue, BlockPos posLocale, BlockState etat) {
        return peint.choisir(marques, vue, posVue, posLocale, etat);
    }
}
