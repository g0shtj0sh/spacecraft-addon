package fr.spaceaddition.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.client.render.ship.ShipEntityRenderer;
import com.spacecraft.client.render.ship.ShipRenderState;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.client.CloakRender;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Un vaisseau camouflé est dessiné par nous, en morceaux ; les autres ne changent pas. */
@Mixin(ShipEntityRenderer.class)
abstract class ShipEntityRendererMixin {
	@Inject(method = "extractRenderState(Lcom/spacecraft/ship/ShipEntity;Lcom/spacecraft/client/render/ship/ShipRenderState;F)V", at = @At("TAIL"))
	private void spaceaddition$take(ShipEntity ship, ShipRenderState state, float partialTicks, CallbackInfo ci) {
		CloakRender.extract(ship, state, partialTicks);
	}

	@Inject(method = "submit(Lcom/spacecraft/client/render/ship/ShipRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"))
	private void spaceaddition$draw(ShipRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		CloakRender.submit(state, poseStack, collector);
	}
}
