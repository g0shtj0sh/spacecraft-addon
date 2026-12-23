package fr.scaddons.horizon.client.mixin;

import com.spacecraft.client.render.ship.ShipPartRenderers;
import fr.scaddons.horizon.client.Rapproche;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Pièces mobiles du même vaisseau (rotors, flammes, roues, pistons, tourelles) : voir Rapproche. */
@Mixin(value = ShipPartRenderers.class, remap = false)
public abstract class RapprochePiecesMixin {
    @ModifyVariable(method = "submit(Lcom/spacecraft/client/render/ship/ShipRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V", at = @At("HEAD"), argsOnly = true, require = 1)
    private static SubmitNodeCollector sc_horizon$rapprocher(SubmitNodeCollector c) {
        return Rapproche.pieces(c);
    }
}
