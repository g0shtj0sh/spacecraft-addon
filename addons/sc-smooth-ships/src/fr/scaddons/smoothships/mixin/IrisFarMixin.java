package fr.scaddons.smoothships.mixin;

import com.mojang.blaze3d.opengl.GlProgram;
import fr.scaddons.smoothships.Loin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Après les uniformes d'Iris : voir Loin. Si Iris a changé, rien ne s'applique et SC Horizon garde la main. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.programs.ExtendedShader", remap = false)
public abstract class IrisFarMixin {
	@Unique private boolean smoothships$releve;

	@Inject(method = "iris$setupState", at = @At("TAIL"), require = 0)
	private void smoothships$far(CallbackInfo c) { smoothships$releve = Loin.programme((GlProgram) (Object) this, smoothships$releve); }
}
