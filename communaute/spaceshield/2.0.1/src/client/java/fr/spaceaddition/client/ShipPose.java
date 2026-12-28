package fr.spaceaddition.client;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

/** La place d'un vaisseau au moment exact de l'image. */
final class ShipPose {
	/** L'avancée dans le tick de l'image en cours, la même que celle des vaisseaux. */
	static float partial;

	private ShipPose() {
	}

	static void init() {
		LevelRenderEvents.END_EXTRACTION.register(context -> partial = context.deltaTracker().getGameTimeDeltaPartialTick(true));
	}

	static ShipTransform of(ShipEntity ship, float partial) {
		return ship.getClientExtension() instanceof ClientShipState state ? state.renderTransform(partial) : ship.getTransform();
	}
}
