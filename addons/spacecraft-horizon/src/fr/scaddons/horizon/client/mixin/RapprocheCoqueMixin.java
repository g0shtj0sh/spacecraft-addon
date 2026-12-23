package fr.scaddons.horizon.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import fr.scaddons.horizon.client.Rapproche;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Coque d'un vaisseau plus grand que la vue, avec un shader : voir Rapproche. */
@Mixin(value = ShipLayerMesh.class, remap = false)
public abstract class RapprocheCoqueMixin {
    @ModifyVariable(method = {"emit", "emitOutline"}, at = @At("HEAD"), argsOnly = true, require = 2)
    private VertexConsumer sc_horizon$rapprocher(VertexConsumer b) {
        return Rapproche.sommets(b);
    }
}
