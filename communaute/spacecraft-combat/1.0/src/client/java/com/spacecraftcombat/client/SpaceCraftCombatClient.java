package com.spacecraftcombat.client;

import com.spacecraft.client.hud.ModHud;
import com.spacecraft.client.render.ship.ShipPartRenderers;
import com.spacecraftcombat.client.hud.CombatHud;
import com.spacecraftcombat.client.render.ArmModel;
import com.spacecraftcombat.client.render.ArmMotions;
import com.spacecraftcombat.client.render.ArmRenderer;
import com.spacecraftcombat.client.render.MeshModel;
import com.spacecraftcombat.client.render.MeshState;
import com.spacecraftcombat.client.render.ShotModel;
import com.spacecraftcombat.client.render.ShotRenderer;
import com.spacecraftcombat.client.sound.CombatSounds;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.net.DamagePayload;
import com.spacecraftcombat.net.EffectsPayload;
import com.spacecraftcombat.net.HudPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.model.loading.v1.UnbakedModelDeserializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

public final class SpaceCraftCombatClient implements ClientModInitializer {
	private static final int PRUNE_TICKS = 100;

	@Override
	public void onInitializeClient() {
		UnbakedModelDeserializer.register(CombatContent.id("mesh"), (json, context) -> {
			// Un rechargement des ressources relit aussi les parties mobiles.
			ArmModel.clear();
			ShotModel.clear();
			return MeshModel.read(json);
		});
		CustomUnbakedBlockStateModel.register(CombatContent.id("mesh"), MeshState.CODEC);
		ShipPartRenderers.register(new ArmRenderer());
		BlockEntityRendererRegistry.register(CombatContent.weaponType, context -> new ArmRenderer.Ground<>());
		BlockEntityRendererRegistry.register(CombatContent.antiEmpType, context -> new ArmRenderer.Ground<>());
		LevelRenderEvents.COLLECT_SUBMITS.register(ShotRenderer::collect);

		ClientPlayNetworking.registerGlobalReceiver(EffectsPayload.TYPE, (payload, context) -> ShotRenderer.accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(HudPayload.TYPE, (payload, context) -> CombatClientState.accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(DamagePayload.TYPE, (payload, context) -> CombatClientState.accept(payload));

		CombatKeys.initialize();
		WeaponSheet.initialize();
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, CombatContent.id("combat"), ModHud.gated(new CombatHud()));
		ClientTickEvents.START_CLIENT_TICK.register(CombatKeys::before);
		ClientTickEvents.END_CLIENT_TICK.register(CombatKeys::after);
		ClientTickEvents.END_LEVEL_TICK.register(level -> {
			ShotRenderer.tick(level);
			if (level.getGameTime() % PRUNE_TICKS == 0) {
				ArmMotions.prune(level.getGameTime());
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> clear());
		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> clear());
	}

	private static void clear() {
		ShotRenderer.clear();
		CombatSounds.clear();
		ArmMotions.clear();
		CombatClientState.accept(HudPayload.EMPTY);
	}
}
