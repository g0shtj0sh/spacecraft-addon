package fr.scaddons.utilities.client.mixin;
import com.spacecraft.client.render.ship.ShipBlockAndTintGetter;
import fr.scaddons.utilities.client.Modules;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value = ShipBlockAndTintGetter.class, remap = false)
public class VueVaisseau implements Modules.Porteur {
    @Shadow @Final private BlockPos seedOrigin;
    @Unique private Modules.Lieu ju$lieu;
    @Inject(method = "<init>", at = @At("RETURN"))
    private void ju$garder(@Coerce Object blocs, @Coerce Object lumiere, BlockPos origine, @Coerce Object monde, @Coerce Object pose, CallbackInfo ci) { ju$lieu = ((Modules.Porteur) blocs).ju$lieu(); }
    @Override public Modules.Lieu ju$lieu() { return ju$lieu; }
    @Override public BlockPos ju$local(BlockPos p) { return p.subtract(seedOrigin); }
}
