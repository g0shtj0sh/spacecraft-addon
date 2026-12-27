package fr.scaddons.utilities.client.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.scaddons.utilities.client.Modules;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Le calcul fait sur un autre fil emporte le lieu avec lui. */
@Mixin(targets = "com.spacecraft.client.render.ship.ShipMesh$LightJob", remap = false)
public class LumiereFil {
    @Unique private Modules.Lieu ju$lieu;
    @Inject(method = "<init>", at = @At("RETURN")) private void ju$garder(CallbackInfo ci) { ju$lieu = Modules.lieu(); }
    @WrapMethod(method = "run") private void ju$avec(Operation<Void> suite) { Modules.dans(ju$lieu, () -> suite.call()); }
}
