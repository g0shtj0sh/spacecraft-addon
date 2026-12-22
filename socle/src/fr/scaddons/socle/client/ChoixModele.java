package fr.scaddons.socle.client;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Modèle qui dépend des marques du bloc (ex. version violette d'un bloc créatif).
 * Monde : l'addon l'emballe dans un modèle Fabric (emitQuads lit SocleClient.marques) ;
 * vaisseaux : le socle choisit le modèle au moment de construire le maillage (ShipMeshBuilderMixin).
 */
public interface ChoixModele {
    BlockStateModel choisir(int marques);

    /** Même choix avec la position du bloc (monde, ou locale au vaisseau), pour un motif qui continue d'un bloc à l'autre. */
    default BlockStateModel choisir(int marques, BlockPos pos) {
        return choisir(marques);
    }

    /**
     * Même choix avec accès aux blocs voisins (textures connectées). vue et posVue servent à LIRE (états, SocleClient.marques) ;
     * posLocale cale le motif. Appelé pendant le maillage, sur un autre fil : ne garder ni vue ni posVue après l'appel.
     */
    default BlockStateModel choisir(int marques, BlockAndTintGetter vue, BlockPos posVue, BlockPos posLocale, BlockState etat) {
        return choisir(marques, posLocale);
    }

    static BlockStateModel resoudre(BlockStateModel model, int marques, BlockAndTintGetter vue, BlockPos posVue, BlockPos posLocale, BlockState etat) {
        for (int i = 0; i < 4 && model instanceof ChoixModele c; i++) {
            BlockStateModel suivant = c.choisir(marques, vue, posVue, posLocale, etat);
            if (suivant == model) break;
            model = suivant;
        }
        return model;
    }

    /** Choix final : un modèle choisi peut lui-même dépendre des marques (deux addons sur le même bloc). */
    static BlockStateModel resoudre(BlockStateModel model, int marques, BlockPos pos) {
        for (int i = 0; i < 4 && model instanceof ChoixModele c; i++) {
            BlockStateModel suivant = c.choisir(marques, pos);
            if (suivant == model) break;
            model = suivant;
        }
        return model;
    }
}
