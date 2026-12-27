package fr.scaddons.resizer.mixin;

import com.spacecraft.paint.Paintable;
import fr.scaddons.resizer.TrancheBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Une tranche se peint comme le reste de l'armure, finitions comprises. */
@Mixin(value = Paintable.class, remap = false)
public abstract class PeintureMixin {
    @Inject(method = "accepts", at = @At("RETURN"), cancellable = true)
    private static void scresizer$accepte(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && state.getBlock() instanceof TrancheBlock) cir.setReturnValue(true);
    }
}
