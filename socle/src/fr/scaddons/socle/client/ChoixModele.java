package fr.scaddons.socle.client;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;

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
