package fr.scaddons.utilities.mixin;
import com.spacecraft.grid.GridContext;
import com.spacecraft.combat.CrashBlasts;
import fr.scaddons.utilities.BouclierEntite;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Un réservoir que le bouclier sauve ne doit ni se vider ni exploser. Le meulage (breaking + reactorsOnly) n'est pas touché. */
@Mixin(value = CrashBlasts.class, remap = false)
public class Souffle {
    @Inject(method = "arm", at = @At("HEAD"), cancellable = true)
    private static void ju$sauve(GridContext c, BlockPos p, float points, boolean cede, Supplier<?> q, boolean reacteurs, CallbackInfoReturnable<CrashBlasts.Blast> r) {
        if (!(cede && reacteurs) && BouclierEntite.couvre(c)) r.setReturnValue(null);
    }
}
