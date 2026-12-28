package fr.scaddons.creatif.client.mixin;

import com.spacecraft.client.render.ship.ShipLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sommets d'une couche de section, pour les lire par petits morceaux (jamais modifiés). */
@Mixin(ShipLayerMesh.class)
public interface ShipLayerMeshAccessor {
    @Accessor("positions") float[] sca$positions();
}
