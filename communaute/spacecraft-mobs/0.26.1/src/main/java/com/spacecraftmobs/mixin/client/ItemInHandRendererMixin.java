package com.spacecraftmobs.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraftmobs.LaserRifle;
import com.spacecraftmobs.client.laser.LaserClient;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fusil laser en 1re personne : tenu à deux mains, l'autre main ne montre rien. */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void spacecraftMobs$rifle(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand, float attack, ItemStack stack, float lowered, PoseStack pose,
			SubmitNodeCollector collector, int light, CallbackInfo info) {
		boolean rifle = stack.getItem() == LaserRifle.ITEM;

		if (!rifle && !(hand == InteractionHand.OFF_HAND && LaserRifle.held(player)))
			return;

		if (rifle && hand == InteractionHand.MAIN_HAND)
			LaserClient.firstPerson(player, stack, lowered, partial, pose, collector, light);

		info.cancel();
	}
}
