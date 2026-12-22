package fr.scaddons.peinture.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.compat.ShaderPacks;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import fr.scaddons.peinture.client.Fusion;
import fr.scaddons.peinture.client.OmbresFines;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Grandes faces à l'écran, faces d'un bloc dans la passe d'ombres (Fusion.pourOmbres). Rien à refaire quand le joueur change de shader. */
@Mixin(ShipLayerMesh.class)
public abstract class MaillageVaisseauMixin implements OmbresFines {
    @Unique private ShipLayerMesh painter$ombres;

    @Override
    public void painter$ombres(ShipLayerMesh fines) {
        painter$ombres = fines;
    }

    @Inject(method = "emit", at = @At("HEAD"), cancellable = true)
    private void painter$passeOmbres(Matrix4f pose, VertexConsumer tampon, int lumiere, float[] ombres, CallbackInfo ci) {
        if (painter$ombres == null || !Fusion.ombresFines || !ShaderPacks.renderingShadowPass()) return;
        painter$ombres.emit(pose, tampon, lumiere, ombres);
        ci.cancel();
    }
}
