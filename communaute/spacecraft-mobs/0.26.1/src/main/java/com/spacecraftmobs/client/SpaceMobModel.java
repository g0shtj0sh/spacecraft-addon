package com.spacecraftmobs.client;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.model.DefaultedEntityGeoModel;
import com.spacecraftmobs.client.fast.AlphaMap;
import com.spacecraftmobs.client.fast.FastModel;
import net.minecraft.resources.Identifier;

/** Remplace le modèle de GeckoLib par sa version précalculée, refaite à chaque rechargement des ressources. */
public class SpaceMobModel<T extends GeoAnimatable> extends DefaultedEntityGeoModel<T> {
	private final Identifier texture;
	private BakedGeoModel source;
	private BakedGeoModel fast;

	public SpaceMobModel(Identifier id) {
		super(id);
		this.texture = id.withPath(path -> "textures/entity/" + path);
	}

	@Override
	public BakedGeoModel getBakedModel(Identifier location) {
		BakedGeoModel model = super.getBakedModel(location);

		if (model != this.source) {
			this.source = model;
			this.fast = model.isMissingno() ? model : FastModel.bake(model, AlphaMap.load(this.texture.withSuffix(".png")), AlphaMap.load(this.texture.withSuffix("_glowmask.png")));
		}

		return this.fast;
	}
}
