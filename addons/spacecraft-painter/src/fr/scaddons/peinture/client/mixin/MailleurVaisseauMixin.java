package fr.scaddons.peinture.client.mixin;

import com.spacecraft.client.render.ship.ShipMeshBuilder;
import fr.scaddons.peinture.client.Fusion;
import fr.scaddons.peinture.client.PorteTextures;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Retient la texture de chaque face posée dans une couche : le maillage n'en garde que les coordonnées. */
@Mixin(ShipMeshBuilder.class)
public abstract class MailleurVaisseauMixin {
    @Inject(method = "put", at = @At("HEAD"))
    private static void painter$noter(@Coerce Object couche, float x, float y, float z, BakedQuad face, QuadInstance teintes, boolean forme, CallbackInfo ci) {
        ((PorteTextures) couche).painter$noter(Fusion.texture(face));
    }
}
