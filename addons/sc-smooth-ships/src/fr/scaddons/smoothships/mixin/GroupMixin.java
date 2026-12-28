package fr.scaddons.smoothships.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.scaddons.smoothships.Dessin;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Retient à quel dessin du jeu appartient le tampon que SpaceCraft va remplir. */
@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
public abstract class GroupMixin {
	@Shadow @Final private List<StagedVertexBuffer.Draw> draws;
	@Shadow @Final private List<PreparedRenderType> drawRenderTypes;
	@Shadow private StagedVertexBuffer.Draw lastDraw;

	@Inject(method = "getVertexBuilder", at = @At("RETURN"))
	private void smoothships$noter(RenderType type, CallbackInfoReturnable<VertexConsumer> c) {
		Dessin.noter(type, c.getReturnValue(), lastDraw, draws, drawRenderTypes);
	}
}
