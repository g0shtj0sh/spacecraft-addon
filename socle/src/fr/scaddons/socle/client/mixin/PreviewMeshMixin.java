package fr.scaddons.socle.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.client.preview.PreviewMesh;
import fr.scaddons.socle.client.Apercu;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Aperçu 3D d'un plan : modèle et couleur de chaque bloc selon ses marques, sans toucher au maillage de SpaceCraft. */
@Mixin(PreviewMesh.class)
public abstract class PreviewMeshMixin {
    @WrapMethod(method = "build(Lcom/spacecraft/blueprint/BlueprintData;Lnet/minecraft/client/renderer/block/BlockStateModelSet;Lnet/minecraft/client/color/block/BlockColors;I)Lcom/spacecraft/client/preview/PreviewMesh;")
    private static PreviewMesh socle$mailler(BlueprintData plan, BlockStateModelSet models, BlockColors couleurs, int max, Operation<PreviewMesh> op) {
        return Apercu.mailler(plan, () -> op.call(plan, models, couleurs, max), PreviewMesh::tooDetailed);
    }

    @WrapOperation(method = "lambda$build$0", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/BlockStateModelSet;get(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;"))
    private static BlockStateModel socle$modele(BlockStateModelSet models, BlockState state, Operation<BlockStateModel> op,
                                                @Local(argsOnly = true, ordinal = 1) int x, @Local(argsOnly = true, ordinal = 2) int y,
                                                @Local(argsOnly = true, ordinal = 3) int z) {
        return Apercu.modele(op.call(models, state), x, y, z, state);
    }

    @WrapOperation(method = "tint", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/color/block/BlockTintSource;color(Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private static int socle$teinte(BlockTintSource source, BlockState state, Operation<Integer> op) {
        return Apercu.teinte(source, state, () -> op.call(source, state));
    }
}
