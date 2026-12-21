package fr.spacecraftsuit.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.spacecraftsuit.SuitSlot;
import fr.spacecraftsuit.client.ClientLooks;
import fr.spacecraftsuit.client.JetpackPose;
import fr.spacecraftsuit.client.SuitRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
	/**
	 * Ne touche qu'à la photo du joueur prise pour l'affichage : l'armure et les élytres restent équipées et actives.
	 * Un joueur invisible garde l'affichage normal, sinon le scaphandre changerait l'effet de la potion.
	 */
	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
		at = @At("TAIL")
	)
	private void spacecraftSuit$wearSuit(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
		JetpackPose.Pose flight = entity instanceof Player flyer ? JetpackPose.update(flyer, partialTicks, state.bodyRot) : null;
		state.setData(JetpackPose.KEY, flight);
		if (flight != null) {
			// En vol, on ne marche pas : plus de balancement de bras et de jambes.
			state.walkAnimationSpeed *= 1.0F - flight.weight();
		}
		SuitRender.State suit = entity instanceof Player player && !state.isInvisible ? ClientLooks.renderState(player) : null;
		// La cape du scaphandre flotte comme celle de Minecraft.
		state.setData(SuitRender.KEY, suit == null ? null : suit.withCape(SuitRender.CAPE_REST + state.capeLean / 2.0F + state.capeFlap));
		if (suit == null) {
			return;
		}
		state.headEquipment = ItemStack.EMPTY;
		state.chestEquipment = ItemStack.EMPTY;
		state.legsEquipment = ItemStack.EMPTY;
		state.feetEquipment = ItemStack.EMPTY;
		state.headItem.clear();
		state.wornHeadType = null;
		state.showCape = false;
		state.showJacket = false;
		state.showLeftSleeve = false;
		state.showRightSleeve = false;
		state.showLeftPants = false;
		state.showRightPants = false;
	}

	/** Le corps penche en vol, après l'orientation normale du joueur. */
	@Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
	private void spacecraftSuit$leanInFlight(AvatarRenderState state, PoseStack poseStack, float bodyRot, float scale, CallbackInfo ci) {
		JetpackPose.Pose pose = state.getData(JetpackPose.KEY);
		if (pose != null) {
			JetpackPose.rotate(pose, poseStack, scale);
		}
	}

	/** Le bras à la première personne porte aussi le scaphandre. */
	@WrapMethod(method = "renderHand")
	private void spacecraftSuit$firstPersonArm(
		PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin, ModelPart arm, boolean hasSleeve, Operation<Void> original
	) {
		LocalPlayer player = Minecraft.getInstance().player;
		SuitRender.State suit = player == null || player.isInvisible() ? null : ClientLooks.renderState(player);
		original.call(poseStack, collector, light, skin, arm, hasSleeve && suit == null);
		if (suit != null) {
			PlayerModel model = ((AvatarRenderer<?>) (Object) this).getModel();
			SuitSlot slot = arm == model.rightArm ? SuitSlot.RIGHT_ARM : SuitSlot.LEFT_ARM;
			SuitRender.submitSlot(arm, slot, suit, poseStack, collector, light, OverlayTexture.NO_OVERLAY);
		}
	}
}
