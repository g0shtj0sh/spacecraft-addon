package com.spacecraftmobs.client;

import com.spacecraft.client.render.ship.ShipPartRenderers;
import com.spacecraftmobs.Beant;
import com.spacecraftmobs.BeantWatch;
import com.spacecraftmobs.BenchMenu;
import com.spacecraftmobs.InhibitorMenu;
import com.spacecraftmobs.HullDweller;
import com.spacecraftmobs.MobKind;
import com.spacecraftmobs.Olivine;
import com.spacecraftmobs.SpaceCraftMobs;
import com.spacecraftmobs.Toxic;
import com.spacecraftmobs.client.compat.HullFollower;
import com.spacecraftmobs.client.compat.ShipInhibitors;
import com.spacecraftmobs.client.laser.LaserClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.NoopRenderer;

public final class SpaceCraftMobsClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		MobsBench.init();
		LaserClient.initialize();
		MenuScreens.register(BenchMenu.TYPE, BenchScreen::new);
		MenuScreens.register(InhibitorMenu.TYPE, InhibitorScreen::new);
		HullDweller.clientFollower = HullFollower::tick;
		Beant.sight = BeantSight::visible;
		Beant.report = beant -> ClientPlayNetworking.send(new BeantWatch.Seen(beant.getId()));
		SpaceCraftMobs.TYPES.forEach((kind, type) ->
				EntityRendererRegistry.register(type, context -> new SpaceMobRenderer<>(context, kind)));
		BlockEntityRendererRegistry.register(Olivine.INHIBITOR_ENTITY, InhibitorRenderer::new);
		ShipPartRenderers.register(new ShipInhibitors());
		EntityRendererRegistry.register(SpaceCraftMobs.MAXI_PART, NoopRenderer::new);
		EntityRendererRegistry.register(Toxic.PUDDLE, context -> new SpaceMobRenderer<>(context, MobKind.FLAQUE));
		EntityRendererRegistry.register(Toxic.SPIT, context -> new ToxicGlobRenderer<>(context, "crachat_toxique"));
		EntityRendererRegistry.register(Toxic.BOMB, context -> new ToxicGlobRenderer<>(context, "bombe_toxique"));
		ParticleProviderRegistry.getInstance().register(Toxic.DROP, sprites -> new ToxicParticle.Provider(sprites, false));
		ParticleProviderRegistry.getInstance().register(Toxic.BUBBLE, sprites -> new ToxicParticle.Provider(sprites, true));
	}
}
