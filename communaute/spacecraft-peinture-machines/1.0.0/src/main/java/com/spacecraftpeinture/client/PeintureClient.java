// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.client;

import com.spacecraft.client.render.connected.ConnectedModel;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraftpeinture.Peinture;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.SpriteSourceRegistry;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

public final class PeintureClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SpriteSourceRegistry.register(Peinture.id("coques"), Coques.CODEC);
		ModelLoadingPlugin.register(context -> {
			// Un modèle cuit sert à plusieurs états : une seule enveloppe, donc un seul cache, par modèle et par rechargement.
			Map<BlockStateModel, ModelePeignable> models = new ConcurrentHashMap<>();
			context.modifyBlockModelAfterBake().register((model, bake) -> model != null && concerne(model, bake.state())
				? models.computeIfAbsent(model, ModelePeignable::new) : model);
		});
	}

	/** Tout bloc terminé de SpaceCraft qui n'a pas déjà sa peinture ; le tag, inconnu à ce stade, décide ensuite de ce qui se peint. */
	private static boolean concerne(BlockStateModel model, BlockState state) {
		return !(model instanceof ConnectedModel) && !(model instanceof ModelePeignable) && state.getRenderShape() == RenderShape.MODEL
			&& BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("spacecraft") && BuildStage.isConstructible(state)
			&& BuildStage.isOperational(state);
	}
}
