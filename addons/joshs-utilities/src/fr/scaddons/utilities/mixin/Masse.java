package fr.scaddons.utilities.mixin;
import com.spacecraft.ship.physics.BlockMass;
import fr.scaddons.utilities.Utilities;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value = BlockMass.class, remap = false)
public abstract class Masse {
    @Inject(method = "estimate", at = @At("HEAD"), cancellable = true)
    private static void ju$masse(BlockState s, CallbackInfoReturnable<Double> r) { var f = Utilities.FICHES.get(s.getBlock()); if (f != null) r.setReturnValue(f.masse()); }
}
