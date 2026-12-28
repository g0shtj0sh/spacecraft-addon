package fr.spacebounty.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.spacebounty.BountyPayloads.Board;
import fr.spacebounty.BountyPayloads.Notice;
import fr.spacebounty.SpaceBounty;
import fr.spacebounty.client.mixin.SpecialModelsAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public final class SpaceBountyClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SpecialModelsAccessor.spacebounty$ids().put(SpaceBounty.id("hologram"), HologramRenderer.Unbaked.CODEC);
		SpecialModelsAccessor.spacebounty$ids().put(SpaceBounty.id("portrait"), PortraitRenderer.Unbaked.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Board.TYPE, (board, context) -> {
			Minecraft minecraft = context.client();
			if (minecraft.gui.screen() instanceof BountyScreen screen) {
				screen.update(board);
			} else if (board.open()) {
				minecraft.gui.setScreen(new BountyScreen(board));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Notice.TYPE, (notice, context) -> TrackerHud.notice(notice));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> TrackerHud.clear());
		HudElementRegistry.addLast(SpaceBounty.id("tracker"), TrackerHud::draw);
		// Sans touche au départ : presque toutes sont déjà prises quand on joue avec SpaceCraft.
		KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.spacebounty.open", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.register(SpaceBounty.id("main"))));
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			while (open.consumeClick()) {
				if (minecraft.player != null) {
					minecraft.player.connection.sendCommand("primes");
				}
			}
		});
	}
}
