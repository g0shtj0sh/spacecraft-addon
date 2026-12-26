// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert.client;

import net.fabricmc.api.ClientModInitializer;

public final class SpaceCraftTransfertClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		TransferScreen.listen();
	}
}
