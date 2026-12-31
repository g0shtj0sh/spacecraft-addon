package fr.scaddons.smoothships.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer;
import com.seibel.distanthorizons.common.render.openGl.terrain.GlDhTerrainShaderProgram;
import com.seibel.distanthorizons.core.render.RenderParam;
import fr.scaddons.smoothships.Lointain;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** La boucle sur les morceaux demande leur nombre avant chaque tour : au premier, on dessine tout et on répond « aucun ». */
@Mixin(value = GlDhTerrainShaderProgram.class, remap = false)
public abstract class LointainMixin {
	@Shadow public int uModelOffset;
	@Shadow @Final public static int GL_RECORD_BOUND_INDEX;
	@Shadow private boolean usesQuadRecords() { throw new AssertionError(); }

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/api/objects/util/IDhApiReadOnlyList;size()I", ordinal = 0), require = 0)
	private int smoothships$far(IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> morceaux, Operation<Integer> nombre,
			@Local(argsOnly = true) RenderParam vue, @Local(argsOnly = true) EDhApiTerrainRenderPass passe) {
		GlDhTerrainShaderProgram moi = (GlDhTerrainShaderProgram) (Object) this;
		if (GlDhMetaRenderer.INSTANCE.shaderProgramForThisFrame == moi && usesQuadRecords() && Lointain.libre()
			&& vue.renderDefinition.getTerrainVertexFormat() == EDhApiTerrainVertexFormat.INDEXED_POS_TEXTURE_SIZE_COLORS_OFFSET_BLOCK_MATERIAL_META) {
			moi.bind();
			if (Lointain.dessiner(vue, passe, morceaux, uModelOffset, GL_RECORD_BOUND_INDEX)) return 0;
		}
		return nombre.call(morceaux);
	}
}
