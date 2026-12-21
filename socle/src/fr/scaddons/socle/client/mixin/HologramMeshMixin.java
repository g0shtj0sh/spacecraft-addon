package fr.scaddons.socle.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import fr.scaddons.socle.client.Hologramme;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Maillage de l'hologramme : la couleur de chaque quad prend la teinte du bloc (peinture, violet), sans toucher à SpaceCraft. */
@Mixin(targets = "com.spacecraft.client.projection.HologramMesh")
public abstract class HologramMeshMixin {
    @Inject(method = "build", at = @At("HEAD"))
    private static void socle$debut(BlockPos origin, List<?> cells, List<BlockPos> extras,
                                    net.minecraft.client.renderer.block.BlockStateModelSet models, CallbackInfoReturnable<?> cir) {
        Hologramme.debut(origin);
    }

    @Inject(method = "build", at = @At("RETURN"))
    private static void socle$fin(BlockPos origin, List<?> cells, List<BlockPos> extras,
                                  net.minecraft.client.renderer.block.BlockStateModelSet models, CallbackInfoReturnable<?> cir) {
        Hologramme.fin();
    }

    @ModifyArg(method = "build", at = @At(value = "INVOKE",
        target = "Lcom/spacecraft/client/projection/HologramMesh;put(Lnet/minecraft/client/resources/model/geometry/BakedQuad;FFFFILit/unimi/dsi/fastutil/floats/FloatArrayList;Lit/unimi/dsi/fastutil/floats/FloatArrayList;Lit/unimi/dsi/fastutil/ints/IntArrayList;Lit/unimi/dsi/fastutil/bytes/ByteArrayList;)V"),
        index = 5)
    private static int socle$teinte(int couleur, @Local(argsOnly = true) BlockPos origin, @Local BlockState state,
                                    @Local(ordinal = 0) float ox, @Local(ordinal = 1) float oy, @Local(ordinal = 2) float oz) {
        return Hologramme.couleur(couleur, origin, state, ox, oy, oz);
    }
}
