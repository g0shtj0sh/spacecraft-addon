package fr.scaddons.utilities.client.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.client.render.ship.*;
import fr.scaddons.utilities.client.*;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
/** À bord, SpaceCraft maille un modèle sans lui dire où il est : on lui rend tout de suite celui qui convient à l'endroit. */
@Mixin(value = ShipMeshBuilder.class, remap = false)
public class Mailleur {
    @WrapOperation(method = "build", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockStateModelSet;get(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;"))
    private BlockStateModel ju$choisir(BlockStateModelSet tous, BlockState s, Operation<BlockStateModel> suite, @Local(argsOnly = true) ShipBlockAndTintGetter vue, @Local(name = "pos") BlockPos p) {
        BlockStateModel m = suite.call(tous, s); if (!(m instanceof Modeles.Variable v)) return m; Modules.Porteur q = (Modules.Porteur) (Object) vue; return v.choisir(q.ju$lieu(), q.ju$local(p), vue, p, s);
    }
}
