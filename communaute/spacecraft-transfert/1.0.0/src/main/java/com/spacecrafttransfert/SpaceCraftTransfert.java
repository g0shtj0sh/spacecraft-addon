// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

public final class SpaceCraftTransfert implements ModInitializer {
	public static final String MOD_ID = "spacecraft_transfert";
	public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		TransferPayloads.register();
		Offers.init();
		TransferMenu.init();
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> TransferMenu.register(dispatcher));
	}
}
