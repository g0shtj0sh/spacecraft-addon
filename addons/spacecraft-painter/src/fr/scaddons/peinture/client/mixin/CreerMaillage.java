package fr.scaddons.peinture.client.mixin;

import com.spacecraft.client.render.ship.ShipLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Constructeur privé d'un maillage de vaisseau. */
@Mixin(ShipLayerMesh.class)
public interface CreerMaillage {
    @Invoker("<init>")
    static ShipLayerMesh painter$creer(float[] positions, float[] uvs, int[] couleurs, int[] lumieres, byte[] ombres) {
        throw new AssertionError();
    }
}
