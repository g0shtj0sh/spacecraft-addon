package fr.scaddons.resizer.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.scaddons.resizer.client.Rendu;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un cube de SpaceCraft posé contre une de nos tranches la voit comme sa forme la plus proche : la tôle continue, sans cadre au milieu de la pièce. */
@Mixin(targets = "com.spacecraft.client.render.connected.ConnectedCells", remap = false)
public abstract class RaccordMixin {
    @WrapOperation(method = "geometry", at = @At(value = "INVOKE",
        target = "Lcom/spacecraft/client/render/connected/ConnectedStates;code(Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private int scresizer$pareille(BlockState s, Operation<Integer> op) {
        return op.call(Rendu.pareille(s));
    }
}
