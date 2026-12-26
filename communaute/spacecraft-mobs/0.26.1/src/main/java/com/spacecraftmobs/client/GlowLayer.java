package com.spacecraftmobs.client;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.constant.DataTickets;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer;
import com.spacecraftmobs.client.fast.FastBone;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * Couche lumineuse : seulement les faces qui brillent, et jamais dans les ombres.
 * Rendu « eyes » du jeu (yeux d'araignée), car celui de GeckoLib est inconnu d'Iris et figeait l'écran avec un shader.
 */
public class GlowLayer<T extends Entity & GeoAnimatable, R extends EntityRenderState & GeoRenderState> extends AutoGlowingGeoLayer<T, Void, R> {
	public GlowLayer(GeoRenderer<T, Void, R> renderer) {
		super(renderer);
	}

	@Override
	protected @Nullable RenderType getRenderType(R renderState) {
		return renderState.isInvisible ? null : RenderTypes.eyes(getTextureResource(renderState));
	}

	@Override
	public void submitRenderTask(RenderPassInfo<R> info, SubmitNodeCollector renderTasks) {
		if (!info.willRender() || ShadowPass.active())
			return;

		RenderType type = getRenderType(info.renderState());

		if (type != null)
			SpaceMobRenderer.submitModel(info, renderTasks.order(1), type, FastBone.Mode.GLOW, getBrightness(info.renderState()));
	}
}
