package fr.spaceaddition.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import fr.spaceaddition.client.Cloaks;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ceux qui sont à bord d'un vaisseau camouflé disparaissent avec lui. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
	private boolean spaceaddition$hide(boolean drawn, @Local(argsOnly = true) Entity entity) {
		return drawn && !Cloaks.hides(entity);
	}
}
