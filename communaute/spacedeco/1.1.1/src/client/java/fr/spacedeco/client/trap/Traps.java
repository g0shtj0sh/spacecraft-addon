package fr.spacedeco.client.trap;

import fr.spacedeco.trap.TrapMotion;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

/** Tout ce que les trappes branchent chez le joueur. */
public final class Traps {
	private Traps() {
	}

	public static void initialize() {
		TrapModel.register();
		TrapTints.init();
		ClientPlayNetworking.registerGlobalReceiver(TrapMotion.TYPE, (motion, context) -> TrapMotions.receive(motion));
		LevelRenderEvents.END_EXTRACTION.register(context -> TrapMotions.partial = context.deltaTracker().getGameTimeDeltaPartialTick(true));
		LevelRenderEvents.COLLECT_SUBMITS.register(TrapMotions::collect);
	}

	/** Combien de trappes sont en train de bouger à l'écran. Pour l'essai automatique. */
	public static int moving() {
		return TrapMotions.moving();
	}
}
