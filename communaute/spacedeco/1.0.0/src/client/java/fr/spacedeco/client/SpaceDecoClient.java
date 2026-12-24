package fr.spacedeco.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.resources.Identifier;

public final class SpaceDecoClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		FieldLight.init();
		ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register(FieldPanels::load);
		ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(FieldPanels::unload);
		ClientTickEvents.END_CLIENT_TICK.register(CrossingEffect::tick);
		LevelRenderEvents.END_EXTRACTION.register(context -> CrossingEffect.partial = context.deltaTracker().getGameTimeDeltaPartialTick(true));
		LevelRenderEvents.COLLECT_SUBMITS.register(CrossingEffect::collect);
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath("spacedeco", "crossing"), VeilWaves::screen);
	}
}
