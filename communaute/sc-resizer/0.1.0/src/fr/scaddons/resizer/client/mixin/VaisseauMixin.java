package fr.scaddons.resizer.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.client.render.connected.PaintedPart;
import com.spacecraft.client.render.ship.ShipMeshBuilder;
import fr.scaddons.resizer.client.Rendu;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Maillage des vaisseaux : il ne donne pas les voisines au modèle, on choisit donc la case ici, avec sa peinture et son ombrage de face inclinée. */
@Mixin(value = ShipMeshBuilder.class, remap = false)
public abstract class VaisseauMixin {
    @Shadow
    private PaintedPart painted;
    @Shadow
    private boolean shapeBlock;

    @WrapOperation(method = "build", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"))
    private void scresizer$case(ModelBlockRenderer r, BlockQuadOutput sortie, float x, float y, float z, BlockAndTintGetter vue, BlockPos p,
        BlockState s, BlockStateModel modele, long graine, Operation<Void> op) {
        if (!Rendu.estNotre(modele)) {
            op.call(r, sortie, x, y, z, vue, p, s, modele, graine);
            return;
        }
        BlockStateModelPart part = Rendu.parmi(modele, vue, p, s);
        if (part == null) return;
        shapeBlock = true;
        painted = part instanceof PaintedPart peinte ? peinte : null;
        op.call(r, sortie, x, y, z, vue, p, s, new SingleVariant(part), graine);
    }
}
