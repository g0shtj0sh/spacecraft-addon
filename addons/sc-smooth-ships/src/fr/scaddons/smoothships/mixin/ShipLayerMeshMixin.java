package fr.scaddons.smoothships.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import fr.scaddons.smoothships.Dessin;
import fr.scaddons.smoothships.MaillageGarde;
import fr.scaddons.smoothships.Memoire;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Priorité haute : Horizon peut remplacer le tampon avant nous, on le voit et on lui laisse la main. */
@Mixin(value = ShipLayerMesh.class, remap = false, priority = 2000)
public abstract class ShipLayerMeshMixin implements MaillageGarde {
	@Shadow @Final private byte[] quadShades;
	@Unique private Memoire.Tampon smoothships$tampon;

	@Override public Memoire.Tampon smoothships$tampon() { return smoothships$tampon; }
	@Override public void smoothships$tampon(Memoire.Tampon t) { smoothships$tampon = t; }
	@Override public byte[] smoothships$rangs() { return quadShades; }

	@Inject(method = "emit", at = @At("HEAD"), cancellable = true)
	private void smoothships$emit(Matrix4f pose, VertexConsumer tampon, int lumiere, float[] ombrages, CallbackInfo c) {
		if (Dessin.prendre((ShipLayerMesh) (Object) this, pose, tampon, lumiere, ombrages)) c.cancel();
	}
}
