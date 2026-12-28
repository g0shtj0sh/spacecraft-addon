package fr.spaceaddition.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.client.render.ship.ShipOutlineRenderer;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.client.Cloaks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** Ni contour du bloc visé, ni fissures, ni hologramme autour d'un vaisseau qu'on ne voit pas. */
@Mixin(ShipOutlineRenderer.class)
abstract class ShipOutlineRendererMixin {
	@WrapMethod(method = "pushBlockFrame")
	private static boolean spaceaddition$hide(PoseStack poseStack, ShipEntity ship, BlockPos local, Vec3 camera, float partialTicks, Operation<Boolean> original) {
		return !Cloaks.veiled(ship) && original.call(poseStack, ship, local, camera, partialTicks);
	}
}
