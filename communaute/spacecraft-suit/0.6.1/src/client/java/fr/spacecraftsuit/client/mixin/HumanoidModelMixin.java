package fr.spacecraftsuit.client.mixin;

import fr.spacecraftsuit.client.JetpackPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
	/** Bras, jambes et tête en vol, par-dessus la pose normale de Minecraft. */
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void spacecraftSuit$flyingPose(HumanoidRenderState state, CallbackInfo ci) {
		JetpackPose.Pose pose = state.getData(JetpackPose.KEY);
		if (pose != null) {
			JetpackPose.pose((HumanoidModel<?>) (Object) this, state, pose);
		}
	}
}
