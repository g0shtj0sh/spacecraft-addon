package fr.scaddons.smoothships.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.scaddons.smoothships.Dessin;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Dessine les maillages gardés juste avant les sommets de ce même dessin, vide ou non. */
@Mixin(RenderTypeFeatureRenderer.class)
public abstract class ExecuteMixin {
	@WrapOperation(method = "executeGroup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/StagedVertexBuffer;getExecuteInfo(Lnet/minecraft/client/renderer/StagedVertexBuffer$Draw;)Lnet/minecraft/client/renderer/StagedVertexBuffer$ExecuteInfo;"))
	private StagedVertexBuffer.ExecuteInfo smoothships$dessiner(StagedVertexBuffer tampon, StagedVertexBuffer.Draw dessin, Operation<StagedVertexBuffer.ExecuteInfo> suite) {
		Dessin.executer(dessin);
		return suite.call(tampon, dessin);
	}
}
