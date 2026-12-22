package fr.spacecraftaddon.glass.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.spacecraftaddon.glass.GlassConnect;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ModelBlockRenderer.class)
public abstract class ModelBlockRendererMixin {
    @WrapMethod(method = "tesselateBlock")
    private void glass$wrap(BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level,
                            BlockPos pos, BlockState state, BlockStateModel model, long seed,
                            Operation<Void> original) {
        if (!GlassConnect.isGlass(state)) {
            original.call(output, x, y, z, level, pos, state, model, seed);
            return;
        }
        BlockQuadOutput wrapped = (qx, qy, qz, quad, instance) ->
                output.put(qx, qy, qz, GlassConnect.remap(quad, level, pos), instance);
        original.call(wrapped, x, y, z, level, pos, state, model, seed);
    }
}
