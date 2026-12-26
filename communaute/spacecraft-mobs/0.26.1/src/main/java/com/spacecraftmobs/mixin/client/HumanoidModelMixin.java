package com.spacecraftmobs.mixin.client;

import com.spacecraftmobs.client.laser.LaserClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pose du porteur du fusil laser ; l'armure passe par la même méthode et suit donc les bras. */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void spacecraftMobs$stance(HumanoidRenderState state, CallbackInfo info) {
		LaserClient.Stance stance = state.getData(LaserClient.STANCE);

		if (stance != null)
			LaserClient.apply((HumanoidModel<?>)(Object)this, state, stance);
	}
}
