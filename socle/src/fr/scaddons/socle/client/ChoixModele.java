package fr.scaddons.socle.client;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;

/**
 * Modèle qui dépend des marques du bloc (ex. version violette d'un bloc créatif).
 * Monde : l'addon l'emballe dans un modèle Fabric (emitQuads lit SocleClient.marques) ;
 * vaisseaux : le socle choisit le modèle au moment de construire le maillage (ShipMeshBuilderMixin).
 */
public interface ChoixModele {
    BlockStateModel choisir(int marques);
}
