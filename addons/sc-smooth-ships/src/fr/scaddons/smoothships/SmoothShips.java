package fr.scaddons.smoothships;

import com.mojang.blaze3d.platform.InputConstants;
import com.spacecraft.client.input.ModKeyMappings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Garde les vaisseaux de SpaceCraft dans la carte graphique au lieu de les recalculer à chaque image. */
public final class SmoothShips implements ClientModInitializer {
	public static final String ID = "sc_smooth_ships";
	public static final Logger LOG = LoggerFactory.getLogger(ID);

	/** Panne demandée exprès par le banc d'essai (-Dsc_smooth_ships.test=...) ; vide chez les joueurs. */
	private static String essai = System.getProperty("sc_smooth_ships.test", "");

	static boolean essai(String nom) { return !essai.isEmpty() && essai.equals(nom); }

	@Override
	public void onInitializeClient() {
		Reglages.lire();
		Rapport.enregistrer();
		// Sans touche au départ : le joueur en choisit une s'il en veut une.
		KeyMapping bascule = KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + ID + ".toggle",
			InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), ModKeyMappings.CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(jeu -> {
			while (bascule.consumeClick()) {
				Reglages.actif = !Reglages.actif;
				Reglages.ecrire();
				if (jeu.player != null) jeu.player.sendOverlayMessage(Component.translatable(ID + (Reglages.actif ? ".on" : ".off")));
			}
		});
	}
}
