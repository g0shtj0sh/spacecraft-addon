package com.spacecraftmobs.client.fast;

import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jspecify.annotations.Nullable;

/** Modèle GeckoLib précalculé, voir {@link FastBone}. */
public final class FastModel extends BakedGeoModel {
	private FastModel(BakedGeoModel source, GeoBone[] bones) {
		super(bones, source.locators(), source.properties());
	}

	public static FastModel bake(BakedGeoModel source, @Nullable AlphaMap alpha, @Nullable AlphaMap glow) {
		GeoBone[] bones = new GeoBone[source.topLevelBones().length];

		for (int i = 0; i < bones.length; i++)
			bones[i] = FastBone.bake(null, source.topLevelBones()[i], alpha, glow);

		return new FastModel(source, bones);
	}

	public <R extends GeoRenderState> void render(FastBone.Mode mode, RenderPassInfo<R> info, VertexConsumer consumer, int light, int overlay, int color) {
		FastBone.withMode(mode, () -> render(info, consumer, light, overlay, color));
	}
}
