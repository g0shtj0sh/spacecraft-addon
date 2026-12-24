package fr.spacemenu;

import fr.spacemenu.space.SpaceSceneRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;

public final class SpaceMenuClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		PictureInPictureRendererRegistry.register(context -> new SpaceSceneRenderer());
	}
}
