package fr.spaceradar.client;

import com.spacecraft.client.hud.ModHud;
import com.spacecraft.client.render.ship.ShipPartRenderers;
import fr.spaceradar.RadarBlocks;
import fr.spaceradar.RadarPayloads;
import fr.spaceradar.SpaceRadar;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public final class SpaceRadarClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		BlockEntityRenderers.register(RadarBlocks.RADAR_ENTITY, context -> new RadarRenderer());
		ShipPartRenderers.register(new ShipRadars());
		ClientPlayNetworking.registerGlobalReceiver(RadarPayloads.Sweep.TYPE, (sweep, context) -> Contacts.receive(sweep));
		ClientPlayNetworking.registerGlobalReceiver(RadarPayloads.Pace.TYPE, (pace, context) -> RadarHead.pace(pace.radar(), pace.speed()));
		HudElementRegistry.addLast(SpaceRadar.id("cockpit"), ModHud.gated(new CockpitRadar()));
		MenuScreens.register(RadarBlocks.MENU, RadarScreen::new);
		RadarHum.initialize();
		ClientTickEvents.END_LEVEL_TICK.register(level -> {
			Contacts.tick(level);
			RadarHum.tick(level);
		});
	}
}
