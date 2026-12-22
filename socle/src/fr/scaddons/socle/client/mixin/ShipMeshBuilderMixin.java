package fr.scaddons.socle.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.client.render.ship.ShipMeshBuilder;
import fr.scaddons.socle.client.ChoixModele;
import fr.scaddons.socle.client.PorteMarques;
import fr.scaddons.socle.client.TeintePente;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Maillage des vaisseaux : modèle « selon les marques » (ChoixModele), et teinte rendue aux faces inclinées. */
@Mixin(ShipMeshBuilder.class)
public abstract class ShipMeshBuilderMixin {
    @Shadow @Final private BlockColors blockColors;

    @WrapOperation(method = "build", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"))
    private void socle$choix(ModelBlockRenderer renderer, BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter getter,
                               BlockPos pos, BlockState state, BlockStateModel model, long seed, Operation<Void> op) {
        if (model instanceof ChoixModele && getter instanceof PorteMarques p) {
            model = ChoixModele.resoudre(model, p.sca$marque(pos), getter, pos, p.sca$local(pos), state);
        }
        TeintePente.debut(blockColors, getter, pos, state);
        try {
            op.call(renderer, output, x, y, z, getter, pos, state, model, seed);
        } finally {
            TeintePente.fin();
        }
    }

    @ModifyArg(method = "put", at = @At(value = "INVOKE", target = "Lcom/spacecraft/client/render/ship/ShipLayerMesh$Builder;vertex(FFFFFII)V"), index = 5)
    private static int socle$teintePente(int couleur, @Local(argsOnly = true) BakedQuad quad, @Local(ordinal = 0) int inclinaison) {
        return inclinaison >= 0 ? TeintePente.de(quad) : couleur;
    }
}
