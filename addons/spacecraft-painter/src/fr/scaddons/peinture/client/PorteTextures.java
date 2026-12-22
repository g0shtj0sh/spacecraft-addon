package fr.scaddons.peinture.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Couche de vaisseau en construction, qui retient la texture de chaque face reçue (null : ne pas regrouper). */
public interface PorteTextures {
    void painter$noter(TextureAtlasSprite texture);
}
