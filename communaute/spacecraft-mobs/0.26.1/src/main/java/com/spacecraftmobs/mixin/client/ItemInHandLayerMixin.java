package com.spacecraftmobs.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraftmobs.LaserRifle;
import com.spacecraftmobs.client.laser.LaserClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fusil laser en 3e personne : toujours dans la main droite, orienté pour la pose à deux mains. */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void spacecraftMobs$rifle(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo info) {
		if (stack.getItem() != LaserRifle.ITEM || !(((RenderLayer<?, ?>)(Object)this).getParentModel() instanceof HumanoidModel<?> model) || !(state instanceof HumanoidRenderState humanoid))
			return;

		info.cancel();

		if (item.isEmpty() || arm != state.mainArm)
			return;

		LivingEntity holder = state instanceof AvatarRenderState avatar && Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(avatar.id) instanceof LivingEntity living ? living : null;
		pose.pushPose();
		model.translateToHand(humanoid, HumanoidArm.RIGHT, pose);
		LaserClient.grip(pose, holder);

		if (holder != null)
			LaserClient.remember(holder, pose);

		item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
	}
}
