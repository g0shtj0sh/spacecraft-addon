package fr.scaddons.smoothships.mixin;

import fr.scaddons.smoothships.Dessin;
import net.minecraft.client.renderer.DynamicUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DynamicUniforms.class)
public abstract class EndFrameMixin {
	@Inject(method = "reset", at = @At("TAIL"))
	private void smoothships$fin(CallbackInfo c) { Dessin.finImage(); }
}
