package fr.scaddons.peinture.mixin;

import com.spacecraft.content.block.armor.ArmorShapeBlock;
import fr.scaddons.peinture.glass.GlassShapeBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Une armure collée à une vitre en forme garde sa face (sinon on verrait un trou à travers le verre). */
@Mixin(ArmorShapeBlock.class)
public abstract class ArmorShapeBlockMixin {
    @Inject(method = "skipRendering", at = @At("HEAD"), cancellable = true)
    private void painter$keepFaceBehindGlass(BlockState state, BlockState adjacent, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (adjacent.getBlock() instanceof GlassShapeBlock && !(state.getBlock() instanceof GlassShapeBlock)) {
            cir.setReturnValue(false);
        }
    }
}
