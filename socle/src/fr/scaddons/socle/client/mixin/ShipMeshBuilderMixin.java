package fr.scaddons.socle.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.client.render.ship.ShipMeshBuilder;
import fr.scaddons.socle.client.ChoixModele;
import fr.scaddons.socle.client.PorteMarques;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Maillage des vaisseaux : un modèle « selon les marques » (ChoixModele) prend la variante du bloc. */
@Mixin(ShipMeshBuilder.class)
public abstract class ShipMeshBuilderMixin {
    @WrapOperation(method = "build", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"))
    private void socle$choix(ModelBlockRenderer renderer, BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter getter,
                               BlockPos pos, BlockState state, BlockStateModel model, long seed, Operation<Void> op) {
        if (model instanceof ChoixModele c && getter instanceof PorteMarques p) model = c.choisir(p.sca$marque(pos));
        op.call(renderer, output, x, y, z, getter, pos, state, model, seed);
    }
}
